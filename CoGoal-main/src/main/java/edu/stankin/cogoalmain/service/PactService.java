package edu.stankin.cogoalmain.service;

import edu.stankin.cogoalmain.db.entity.*;
import edu.stankin.cogoalmain.db.entity.States.*;
import edu.stankin.cogoalmain.pojo.dto.GoalApi.*;
import java.time.Instant;
import java.util.*;
import edu.stankin.cogoalmain.db.repo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static edu.stankin.cogoalmain.service.DomainError.*;
import org.springframework.data.domain.Sort;
import java.time.Duration;
import java.net.URI;
import edu.stankin.cogoalmain.config.DemoDepositMode;
import org.springframework.core.env.Environment;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PactService {
    private final GoalRepository goals;
    private final ChatMessageRepository messages;
    private final CheckInRepository reports;
    private final PactLifecycle lifecycle;
    private final Environment environment;

    public Results<PactSummary> list(Long user, PactStatus status, int number, int size) {
        return Results.of(goals.pacts(user, status, page(number, size, Sort.by("id").descending()))
                .map(g -> PactViews.summary(g, user)));
    }

    public PactDetails get(Long user, Long id) {
        var g = find(id);
        return PactViews.details(g, member(g, user));
    }

    public DepositView deposit(Long user, Long id) {
        var g = find(id);
        var d = member(g, user).getDeposit();
        if (d == null) throw missing();
        boolean available = DemoDepositMode.enabled(environment) && canConfirm(g, d, Instant.now());
        String action = available ? "Внести тестовый залог" : null;
        return new DepositView(d.getId(), id, d.getAmount().toPlainString(), "RUB", d.getStatus(),
                d.getStatus().label, action, d.getCreatedAt(), d.getUpdatedAt(), available);
    }

    private boolean canConfirm(Goal g, Deposit deposit, Instant now) {
        return g.getPact().getStatus() == PactStatus.AWAITING_DEPOSITS
                && deposit != null && deposit.getStatus() == DepositStatus.PENDING_PAYMENT
                && InvitationService.firstDeadline(g).isAfter(now);
    }

    @Transactional
    public PactDetails confirmDemoDeposit(Long user, Long id) {
        if (!DemoDepositMode.enabled(environment)) throw missing();
        var g = lock(id);
        var me = member(g, user);
        var d = me.getDeposit();
        if (d != null && d.getStatus() == DepositStatus.PAID && d.isDemo())
            return PactViews.details(g, me);
        Instant now = Instant.now();
        if (!canConfirm(g, d, now))
            throw conflict("DEPOSIT_CLOSED", "Пакт не ожидает тестовый залог или срок уже истёк");
        lifecycle.recordDeposit(g, d, Deposit.DEMO_PREFIX + d.getId(), now);
        return PactViews.details(g, me);
    }

    @Transactional
    public TerminationState vote(Long user, Long id, boolean vote) {
        var g = lock(id);
        var me = member(g, user);
        var now = Instant.now();
        lifecycle.advance(g, now);
        if (!PactViews.termination(g).canTerminate())
            throw conflict("TERMINATION_UNAVAILABLE", "Расторгнуть пакт сейчас нельзя");
        me.setVoted(vote);
        if (g.getPact().getMembers().stream().allMatch(Member::isVoted)) lifecycle.cancel(g, now);
        return PactViews.termination(g);
    }

    public List<MessageView> messages(Long user, Long id, Long before, Long after, int limit) {
        member(find(id), user);
        if (before != null && after != null) throw invalid("after", "Укажите только один курсор");
        var order = after == null ? Sort.by("id").descending() : Sort.by("id");
        var result = new ArrayList<>(messages.history(id, before, after, page(0, limit, order)));
        if (after == null) Collections.reverse(result);
        return result.stream().map(PactViews::message).toList();
    }

    @Transactional
    public MessageView post(Long user, Long id, MessageInput input) {
        var g = find(id);
        var m = new ChatMessage();
        m.setSender(member(g, user).getProfile());
        m.setPact(g.getPact());
        m.setCreatedAt(Instant.now());
        m.setBody(input.text().strip());
        return PactViews.message(messages.save(m));
    }

    public Results<CheckInView> history(Long user, Long id, Long stage, Long participant,
                                        ReportStatus status, int number, int size) {
        member(find(id), user);
        return Results.of(reports.history(id, stage, participant, status, page(number, size, Sort.by("id").descending()))
                .map(c -> PactViews.report(c, user)));
    }

    public CheckInView report(Long user, Long id) {
        var c = reports.findById(id).orElseThrow(DomainError::missing);
        member(find(c.getPact().getId()), user);
        return PactViews.report(c, user);
    }

    @Transactional
    public CheckInView submit(Long user, Long id, CreateCheckInRequest input) {
        var g = lock(id);
        var me = member(g, user);
        var p = g.getPact();
        if (g.getMilestones().isEmpty() != (input.milestoneId() == null))
            throw invalid("milestoneId", "Укажите этап только для цели с этапами");
        var stage = input.milestoneId() == null ? null : GoalService.stage(g, input.milestoneId());
        var now = Instant.now();
        lifecycle.advance(g, now);
        var previous = PactLifecycle.latest(p, me, stage);
        if (previous != null && previous.getStatus() != ReportStatus.REJECTED)
            throw conflict("ALREADY_SUBMITTED", "Отчёт уже принят или ожидает проверки");
        int attempt = previous == null ? 1 : previous.getAttempt() + 1;
        if (attempt > 3) throw conflict("NO_ATTEMPTS_LEFT", "Попытки для этого этапа закончились (3 из 3)");
        if (p.getStatus() != PactStatus.ACTIVE || me.getStatus() != MemberStatus.ACTIVE)
            throw conflict("PACT_INACTIVE", "Для отправки отчёта нужен активный пакт и действующее участие");
        var c = new CheckIn();
        c.setPact(p);
        c.setMember(me);
        c.setMilestone(stage);
        c.setAttempt(attempt);
        c.setSubmittedAt(now);
        c.setAutoApproveAt(now.plus(Duration.ofHours(48)));
        c.setNote(input.comment());
        input.proofs().forEach(proof -> c.getProofs().add(proof(c, proof)));
        reports.saveAndFlush(c);
        p.getReports().add(0, c);
        PactLifecycle.schedule(p, c.getAutoApproveAt());
        return PactViews.report(c, user);
    }

    @Transactional
    public CheckInView review(Long user, Long id, CreateReviewRequest input) {
        var g = lock(reports.pactId(id).orElseThrow(DomainError::missing));
        var me = member(g, user);
        var c = reports.findById(id).orElseThrow(DomainError::missing);
        if (c.getMember().getId().equals(me.getId())) throw forbidden();
        if (!PactViews.canReview(c, user)) throw conflict("REVIEW_CLOSED", "Проверка уже завершена");
        if (input.status() == Decision.REJECTED && (input.comment() == null || input.comment().isBlank()))
            throw invalid("comment", "Укажите причину отклонения");
        c.setReviewer(me.getProfile());
        c.setStatus(input.status() == Decision.APPROVED ? ReportStatus.APPROVED : ReportStatus.REJECTED);
        c.setReviewNote(input.comment());
        c.setResolvedAt(Instant.now());
        lifecycle.advance(g, c.getResolvedAt());
        return PactViews.report(c, user);
    }

    private Proof proof(CheckIn c, ProofInput input) {
        boolean valid = switch (input.type()) {
            case TEXT -> input.description() != null && !input.description().isBlank()
                    && input.externalUrl() == null && input.fileUrl() == null;
            case LINK -> input.fileUrl() == null && webLink(input.externalUrl());
            case FILE -> input.externalUrl() == null && input.fileUrl() != null
                    && input.fileUrl().matches("/files/[A-Za-z0-9_-]+[.][A-Za-z0-9]+");
        };
        if (!valid) throw invalid("proofs", "Проверьте тип и содержание доказательства");
        var proof = new Proof();
        proof.setReport(c);
        proof.setKind(input.type());
        proof.setDescription(input.description());
        proof.setExternalUrl(input.externalUrl());
        proof.setFileUrl(input.fileUrl());
        return proof;
    }

    private boolean webLink(String value) {
        if (value == null) return false;
        try {
            var uri = URI.create(value);
            return uri.getHost() != null && ("https".equalsIgnoreCase(uri.getScheme())
                    || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private Member member(Goal g, Long user) {
        if (g.isDeleted() && g.getPact().getStatus() == PactStatus.FORMING) throw missing();
        return g.getPact().member(user).orElseThrow(DomainError::forbidden);
    }

    private Goal find(Long id) {
        return goals.findByPactId(id).orElseThrow(DomainError::missing);
    }

    private Goal lock(Long id) {
        return goals.lockPact(id).orElseThrow(DomainError::missing);
    }
}
