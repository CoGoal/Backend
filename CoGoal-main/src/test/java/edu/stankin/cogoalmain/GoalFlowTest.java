package edu.stankin.cogoalmain;

import edu.stankin.cogoalmain.pojo.dto.ProfileSnapshot;
import edu.stankin.cogoalmain.db.repo.DepositRepository;
import edu.stankin.cogoalmain.kafka.consumer.DepositListener;
import edu.stankin.cogoalmain.kafka.event.DepositEvent;
import jakarta.validation.Validator;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.data.domain.Pageable;
import edu.stankin.cogoalmain.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@org.springframework.test.context.ActiveProfiles("demo-deposits")
@AutoConfigureMockMvc
class GoalFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JwtEncoder encoder;
    @Autowired ProfileService profiles;
    @Autowired PactLifecycle lifecycle;
    @Autowired InvitationService invitations;
    @Autowired DepositRepository deposits;
    @Autowired Validator validator;
    private static final AtomicLong IDS = new AtomicLong(System.currentTimeMillis());
    private static final String PROOF = """
            {"proofs":[{"type":"TEXT","description":"Результат"}]}
            """;
    private long owner, partner, stranger;

    @BeforeEach void setup() {
        owner = account();
        partner = account();
        stranger = account();
    }

    long account() {
        long id = IDS.incrementAndGet();
        profiles.sync(new ProfileSnapshot(id, "u"+id+"@example.com", "u"+id, "Имя", null, "USER", 1L, null));
        return id;
    }

    String token(long id) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("pact-auth").audience(List.of("pact-main"))
                .subject(Long.toString(id)).issuedAt(now).expiresAt(now.plusSeconds(900)).claim("roles", List.of("USER")).build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    JsonNode call(long user, MockHttpServletRequestBuilder request, int expected) throws Exception {
        var response = mvc.perform(request.header("Authorization", token(user)).contentType("application/json"))
                .andExpect(status().is(expected)).andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray());
    }

    String body(String extra) {
        return """
                {"title":"Java %d","deadline":"%s","categoryId":1,"charityId":1,"depositAmount":"125.05"%s}
                """.formatted(owner, Instant.now().plus(Duration.ofDays(7)), extra);
    }

    JsonNode create(String extra) throws Exception {
        return call(owner, post("/api/v1/goals").content(body(extra)), 201);
    }

    JsonNode read(long user, String path) throws Exception {
        return call(user, get("/api/v1"+path), 200);
    }

    @Test void generatedApiIncludesProtectedPactActions() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/v1/pacts/{pactId}/close-recruitment'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/goals'].post").exists());
    }

    @Test void goalCrudFeedAndAtomicRollback() throws Exception {
        mvc.perform(get("/api/v1/goals")).andExpect(status().isUnauthorized());
        assertThat(read(owner, "/categories").size()).isEqualTo(5);
        assertThat(read(owner, "/charities").size()).isPositive();
        assertThat(read(owner, "/users/u"+partner).has("email")).isFalse();
        call(owner, post("/api/v1/goals").content(body(",\"inviteUsername\":\"unknown\"")), 404);
        call(owner, post("/api/v1/goals").content(body("").replace("125.05","0.00")), 400);
        call(owner, post("/api/v1/goals").content(body(",\"milestones\":[null]")), 400);
        assertThat(read(owner, "/goals/my").get("totalItems").asInt()).isZero();
        var goal = create("");
        assertThat(read(partner, "/goals").get("totalItems").asInt()).isPositive();
        var url = "/api/v1/goals/"+goal.get("id");
        String feed = "/goals?search=java "+owner+"&categoryId=1&size=1";
        assertThat(read(owner, feed).get("totalItems").asInt()).isZero();
        assertThat(read(partner, feed).at("/items/0/depositAmount").asString()).isEqualTo("125.05");
        var byAuthor = "/goals?search=u"+owner+"&withinDays=8";
        assertThat(read(partner, byAuthor+"&depositRange=low").at("/items/0/pactId")).isEqualTo(goal.get("pactId"));
        assertThat(read(partner, byAuthor+"&depositRange=high").get("totalItems").asInt()).isZero();
        call(partner, patch(url).content("{\"title\":\"test\"}"), 403);
        call(partner, delete(url), 403);
        call(owner, get("/api/v1/goals?size=101"), 400);
        var stage = "{\"title\":\"A\",\"deadline\":\""+Instant.now().plusSeconds(7200)+"\"}";
        var added = call(owner, post(url+"/milestones").content(stage), 201);
        var sub = url+"/milestones/"+added.get("id");
        call(owner, patch(url).content("{\"deadline\":\""+Instant.now().plusSeconds(3600)+"\"}"), 400);
        call(owner, patch(sub).content(stage.replace("A","B")), 200);
        call(owner, delete(sub), 204);
        assertThat(call(owner, patch(url).content("{\"title\":\"New\"}"), 200).get("milestones").size()).isZero();
        call(owner, delete(url), 204);
        call(owner, get(url), 404);
    }

    @Test void invitationPrivacyExpiryAndPublication() throws Exception {
        var goal = create(",\"inviteUsername\":\"U"+partner+"\"");
        String path = "/api/v1/goals/"+goal.get("id");
        call(stranger, get(path), 403);
        call(partner, get(path), 200);
        call(stranger, post(path+"/join-requests"), 409);
        call(owner, post(path+"/publish"), 409);
        var incoming = read(partner, "/invitations?direction=incoming").get(0);
        String invite = "/api/v1/invitations/"+incoming.get("id");
        call(stranger, get(invite), 403);
        call(owner, post(invite+"/accept"), 403);
        invitations.expire(Instant.now().plus(Duration.ofHours(49)));
        call(partner, post(invite+"/accept"), 409);
        call(owner, post(path+"/publish"), 200);
        call(stranger, get(path), 200);
        var request = call(stranger, post(path+"/join-requests"), 201);
        call(stranger, post(path+"/join-requests"), 409);
        call(stranger, post("/api/v1/invitations/"+request.get("id")+"/cancel"), 204);
    }

    @Test void declineAndInviteAnotherPartner() throws Exception {
        var goal = create("");
        var url = "/api/v1/goals/"+goal.get("id");
        var invitation = call(owner, post(url+"/invitations").content("{\"username\":\"u"+partner+"\"}"), 201);
        call(partner, post("/api/v1/invitations/"+invitation.get("id")+"/decline"), 204);
        call(stranger, get(url), 403);
        call(owner, post(url+"/invitations").content("{\"username\":\"u"+stranger+"\"}"), 201);
        assertThat(read(stranger, "/invitations?direction=incoming").size()).isOne();
    }

    @Test void lastSeatIsSerialized() throws Exception {
        var goal = create(",\"participantLimit\":5");
        var url = "/api/v1/goals/"+goal.get("id")+"/join-requests";
        for (int i = 0; i < 3; i++) {
            var invite = call(account(), post(url), 201);
            call(owner, post("/api/v1/invitations/"+invite.get("id")+"/accept"), 200);
        }
        var a = call(partner, post(url), 201);
        var b = call(stranger, post(url), 201);
        var pool = Executors.newFixedThreadPool(2);
        var barrier = new CyclicBarrier(2);
        try {
            var calls = List.of(a,b).stream().map(i -> (Callable<Integer>) () -> {
                barrier.await(10, TimeUnit.SECONDS);
                return mvc.perform(post("/api/v1/invitations/"+i.get("id")+"/accept")
                        .header("Authorization", token(owner))).andReturn().getResponse().getStatus();
            }).toList();
            var results = pool.invokeAll(calls);
            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200,409);
        } finally {
            pool.shutdownNow();
        }
        var pact = read(owner, "/pacts/"+goal.get("pactId"));
        assertThat(pact.get("participants").size()).isEqualTo(5);
        assertThat(pact.get("status").asString()).isEqualTo("AWAITING_DEPOSITS");
    }

    long activate() throws Exception {
        var g = create("");
        long pact = g.get("pactId").asLong();
        var url = "/api/v1/goals/"+g.get("id");
        var i = call(partner, post(url+"/join-requests"), 201);
        var accept = "/api/v1/invitations/"+i.get("id")+"/accept";
        call(partner, post(accept), 403);
        call(owner, post(accept), 200);
        call(owner, post(accept), 409);
        call(owner, patch(url).content("{\"depositAmount\":\"1.00\"}"), 409);
        call(owner, delete(url), 409);
        call(stranger, get("/api/v1/pacts/"+pact), 403);
        for (long user : List.of(owner, partner)) {
            var deposit = read(user, "/pacts/"+pact+"/deposits/me").get("id").asLong();
            assertThat(read(user, "/pacts/"+pact).get("status").asString()).isEqualTo("AWAITING_DEPOSITS");
            for (int j=0; j<2; j++)
                lifecycle.paymentConfirmed(pact, user, deposit, new BigDecimal("125.05"), "payment-"+deposit);
        }
        var active = read(owner, "/pacts?status=ACTIVE");
        assertThat(active.get("totalItems").asInt()).isOne();
        assertThat(active.at("/items/0/myStatus").asString()).isEqualTo("ACTIVE");
        assertThat(active.at("/items/0/myCompletedMilestones").asInt()).isZero();
        return pact;
    }

    @Test void demoDepositsOnlyConfirmTheCallerAndActivateAfterEveryonePays() throws Exception {
        var g = create(",\"participantLimit\":3");
        long id = g.get("pactId").asLong();
        String pact = "/pacts/" + id;
        String deposit = pact + "/deposits/me";
        String demo = "/api/v1" + deposit + "/demo";
        call(owner, post(demo), 409);
        for (long user : List.of(partner, stranger)) {
            var i = call(user, post("/api/v1/goals/" + g.get("id") + "/join-requests"), 201);
            call(owner, post("/api/v1/invitations/" + i.get("id") + "/accept"), 200);
        }
        mvc.perform(post(demo)).andExpect(status().isUnauthorized());
        call(account(), post(demo), 403);
        assertThat(read(owner, deposit).get("canConfirmDemo").asBoolean()).isTrue();
        var coins = read(owner, "/users/me").get("coins");
        for (int retry = 0; retry < 2; retry++) {
            var result = call(owner, post(demo), 200);
            assertThat(result.get("status").asString()).isEqualTo("AWAITING_DEPOSITS");
        }
        assertThat(read(owner, deposit).get("canConfirmDemo").asBoolean()).isFalse();
        assertThat(read(partner, deposit).get("status").asString()).isEqualTo("PENDING_PAYMENT");
        assertThat(call(partner, post(demo), 200).get("status").asString()).isEqualTo("AWAITING_DEPOSITS");
        assertThat(call(stranger, post(demo), 200).get("status").asString()).isEqualTo("ACTIVE");
        assertThat(call(stranger, post(demo), 200).get("status").asString()).isEqualTo("ACTIVE");
        assertThat(read(owner, "/users/me").get("coins")).isEqualTo(coins);
        call(owner, post("/api/v1" + pact + "/checkins").content(PROOF), 201);
        lifecycle.tick(id, Instant.now().plus(Duration.ofDays(10)));
        call(owner, post(demo), 409);
        assertThat(deposits.outgoing(Pageable.unpaged())).noneMatch(t -> t.getPactId().equals(id));
    }

    @Test void reviewsAndRewards() throws Exception {
        long pact = activate();
        var path = "/api/v1/pacts/"+pact+"/checkins";
        var c = call(owner, post(path).content(PROOF), 201);
        call(owner, post(path).content(PROOF), 409);
        var url = "/api/v1/checkins/"+c.get("id")+"/reviews";
        String approve = "{\"status\":\"APPROVED\"}";
        call(owner, post(url).content(approve), 403);
        call(stranger, post(url).content(approve), 403);
        call(partner, post(url).content("{\"status\":\"REJECTED\"}"), 400);
        call(partner, post(url).content(approve), 201);
        call(partner, post(url).content(approve), 409);
        call(partner, post(path).content(PROOF), 201);
        lifecycle.tick(pact, Instant.now().plus(Duration.ofHours(49)));
        lifecycle.tick(pact, Instant.now().plus(Duration.ofDays(8)));
        assertThat(read(owner, "/pacts/"+pact).get("status").asString()).isEqualTo("COMPLETED");
        assertThat(read(partner, "/pacts/"+pact+"/checkins?status=AUTO_APPROVED").get("totalItems").asInt()).isOne();
        assertThat(read(owner, "/users/me").get("coins").asInt()).isEqualTo(200);
        var stats = read(partner, "/users/me").get("stats");
        assertThat(stats.get("completedGoals").asInt()).isOne();
        assertThat(stats.get("completedPacts").asInt()).isOne();
        assertThat(read(partner, "/pacts?status=COMPLETED").at("/items/0/myStatus").asString()).isEqualTo("COMPLETED");
    }

    @Test void rejectionLimitAndMissedDeadline() throws Exception {
        var pact = activate();
        String path = "/api/v1/pacts/"+pact;
        for (int attempt=1; attempt<=3; attempt++) {
            var c = call(owner, post(path+"/checkins").content(PROOF), 201);
            assertThat(c.get("attemptNumber").asInt()).isEqualTo(attempt);
            call(partner, post("/api/v1/checkins/"+c.get("id")+"/reviews")
                    .content("{\"status\":\"REJECTED\",\"comment\":\"Недостаточно данных\"}"), 201);
        }
        call(owner, post(path+"/checkins").content(PROOF), 409);
        call(partner, post(path+"/termination-votes"), 409);
        lifecycle.tick(pact, Instant.now().plus(Duration.ofDays(8)));
        assertThat(read(partner, "/pacts/"+pact+"/deposits/me").get("status").asString())
                .isEqualTo("CHARITY_TRANSFER_PENDING");
    }

    @Test void manualCloseDepositEventsAndTimelyMilestone() throws Exception {
        var goal = create("""
                ,"participantLimit":4,"inviteUsername":"u%d",
                "milestones":[{"title":"Этап","deadline":"%s"}]
                """.formatted(partner, Instant.now().plusSeconds(3600)));
        long id = goal.get("pactId").asLong();
        var invite = read(partner, "/invitations?direction=incoming").get(0);
        var path = "/api/v1/pacts/"+id;
        call(partner, post("/api/v1/invitations/"+invite.get("id")+"/accept"), 200);
        assertThat(read(owner, "/pacts/"+id).get("status").asString()).isEqualTo("FORMING");
        call(partner, post(path+"/close-recruitment"), 403);
        call(owner, post(path+"/close-recruitment"), 200);
        call(owner, post(path+"/checkins").content(PROOF), 400);
        var tasks = deposits.outgoing(Pageable.unpaged()).stream().filter(t -> t.getPactId() == id).toList();
        assertThat(tasks).hasSize(2);
        var listener = new DepositListener(mapper, validator, lifecycle);
        for (var task : tasks) {
            var e = DepositEvent.from(task);
            deposits.markPublished(e.depositId(), e.status());
            String json = mapper.writeValueAsString(e).replace("PENDING_PAYMENT", "PAID")
                    .replace("\"paymentId\":null", "\"paymentId\":\"test-"+e.depositId()+"\"");
            assertThatThrownBy(() -> listener.receive(new ConsumerRecord<>("results", 0, 1, "0", json)))
                    .isInstanceOf(IllegalArgumentException.class);
            var record = new ConsumerRecord<>("results", 0, 1, e.depositId().toString(), json);
            listener.receive(record);
            listener.receive(record);
        }
        var input = PROOF.replace("{\"proofs\"", "{\"milestoneId\":"+goal.at("/milestones/0/id")+",\"proofs\"");
        call(owner, post(path+"/checkins").content(input), 201);
        call(partner, post(path+"/checkins").content(input), 201);
        lifecycle.tick(id, Instant.now().plusSeconds(7200));
        assertThat(read(owner, "/pacts/"+id).get("status").asString()).isEqualTo("ACTIVE");
        lifecycle.tick(id, Instant.now().plus(Duration.ofHours(49)));
        assertThat(read(owner, "/pacts/"+id).at("/goal/milestones/0/status").asString()).isEqualTo("COMPLETED");
        assertThat(deposits.outgoing(Pageable.unpaged()).stream().filter(t -> t.getPactId() == id))
                .hasSize(2).allMatch(t -> t.getStatus().name().equals("REFUND_PENDING"));
    }

    @Test void chatAndUnanimousTermination() throws Exception {
        var pact = activate();
        String path = "/api/v1/pacts/"+pact;
        call(stranger, get(path+"/messages"), 403);
        call(partner, post(path+"/messages").content("{\"text\":\"Привет\"}"), 201);
        assertThat(read(owner, "/pacts/"+pact+"/messages").size()).isOne();
        call(partner, post(path+"/termination-votes"), 200);
        call(partner, delete(path+"/termination-votes"), 200);
        call(owner, post(path+"/termination-votes"), 200);
        call(partner, post(path+"/termination-votes"), 200);
        assertThat(read(owner, "/pacts/"+pact).get("status").asString()).isEqualTo("CANCELLED");
        assertThat(read(owner, "/pacts/"+pact+"/deposits/me").get("status").asString()).isEqualTo("REFUND_PENDING");
    }
}
