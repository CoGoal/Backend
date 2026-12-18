package edu.stankin.cogoalmain;

import edu.stankin.cogoalmain.db.entity.States.*;
import edu.stankin.cogoalmain.kafka.event.DepositEvent;
import edu.stankin.cogoalmain.pojo.dto.GoalApi.CreateGoalRequest;
import edu.stankin.cogoalmain.pojo.dto.ProfileSnapshot;
import edu.stankin.cogoalmain.service.*;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.ObjectMapper;

import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@EnabledIfEnvironmentVariable(named = "PACT_TEST_KAFKA", matches = ".+")
@SpringBootTest(properties = {
        "app.pact.payment-events=true", "app.pact.publish-ms=200",
        "spring.datasource.url=jdbc:h2:mem:deposit_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.kafka.listener.auto-startup=true", "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.kafka.consumer.enable-auto-commit=false",
        "spring.kafka.bootstrap-servers=${PACT_TEST_KAFKA}"
})
class DepositKafkaTest {
    static final String PREFIX = "test." + UUID.randomUUID();
    @DynamicPropertySource
    static void topics(DynamicPropertyRegistry registry) {
        registry.add("app.kafka.profile-topic", () -> PREFIX+".profiles");
        registry.add("app.kafka.profile-group", () -> PREFIX+".profile-group");
        registry.add("app.pact.commands-topic", () -> PREFIX+".commands");
        registry.add("app.pact.results-topic", () -> PREFIX+".results");
    }

    @Autowired ProfileService profiles;
    @Autowired GoalService goals;
    @Autowired PactService pacts;
    @Autowired InvitationService invitations;
    @Autowired KafkaTemplate<String,String> kafka;
    @Autowired ObjectMapper mapper;

    @Test void publishesDepositsAndActivatesOnlyAfterBothConfirmations() throws Exception {
        for (long id : List.of(1L,2L)) {
            profiles.sync(new ProfileSnapshot(id, "usr"+id+"@example.com", "usr"+id, "User", null,"USER",1L,null));
        }
        var goal = goals.create(1L, new CreateGoalRequest("Test", null, 1L, Instant.now().plusSeconds(3600),
                "125.05", 1L, null, null, 2));
        var request = invitations.request(2L, goal.id(), null);
        var pact = invitations.accept(1L, request.id());
        Map<String,Object> config = Map.of("bootstrap.servers", System.getenv("PACT_TEST_KAFKA"),
                "group.id", PREFIX+".reader", "auto.offset.reset", "earliest");
        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(PREFIX+".commands"));
            var seen = new HashSet<Long>();
            var end = Instant.now().plusSeconds(30);
            while (seen.size() < 2 && Instant.now().isBefore(end)) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    var event = mapper.readValue(record.value(), DepositEvent.class);
                    assertThat(event.status()).isEqualTo(DepositStatus.PENDING_PAYMENT);
                    assertThat(record.key()).isEqualTo(event.depositId().toString());
                    if (!seen.add(event.depositId())) continue;
                    assertThat(pacts.get(1L, pact.id()).status()).isEqualTo(PactStatus.AWAITING_DEPOSITS);
                    var result = new DepositEvent(1, event.depositId(), pact.id(), event.userId(), event.charityId(),
                            event.amount(), "RUB", DepositStatus.PAID, "test-"+record.key());
                    kafka.send(PREFIX+".results", record.key(), mapper.writeValueAsString(result)).get(10, TimeUnit.SECONDS);
                }
            }
            assertThat(seen).hasSize(2);
            await().atMost(Duration.ofSeconds(20)).until(() -> pacts.get(1L, pact.id()).status() == PactStatus.ACTIVE);
        }
    }
}
