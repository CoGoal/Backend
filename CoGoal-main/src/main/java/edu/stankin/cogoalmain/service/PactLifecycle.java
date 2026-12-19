package edu.stankin.cogoalmain.service;

import edu.stankin.cogoalmain.db.entity.*;
import edu.stankin.cogoalmain.db.entity.States.*;
import java.time.Instant;
import java.util.*;
import edu.stankin.cogoalmain.db.repo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static edu.stankin.cogoalmain.service.DomainError.*;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Transactional
public class PactLifecycle {
    private final GoalRepository goals;
    private final InvitationService invitations;
    private final ProfileSyncLockRepository locks;
    private final UserProfileRepository profiles;
    private final EntityManager em;

    // Called only by a trusted payment adapter after provider verification. Never bind to a public HTTP request.
    public void paymentConfirmed(Long pactId, Long user, Long depositId, BigDecimal rubles, String paymentId) {
        var g = goals.lockPact(pactId).orElseThrow(DomainError::missing);
        var p = g.getPact();
        var deposit = p.member(user).orElseThrow(DomainError::forbidden).getDeposit();
        if (deposit == null || !deposit.getId().equals(depositId) || deposit.getAmount().compareTo(rubles) != 0
                || paymentId == null || paymentId.isBlank() || paymentId.startsWith(Deposit.DEMO_PREFIX)) throw invalid("paymentId", "Платёж не соответствует залогу");
        if (paymentId.equals(deposit.getPaymentId())) return;
        if (p.getStatus() == PactStatus.CANCELLED && deposit.getStatus() == DepositStatus.FAILED) {
            deposit.setPaymentId(paymentId);
            change(deposit, DepositStatus.REFUND_PENDING, Instant.now());
            return;
        }
        if (p.getStatus() != PactStatus.AWAITING_DEPOSITS || deposit.getStatus() != DepositStatus.PENDING_PAYMENT)
            throw conflict("DEPOSIT_CLOSED", "Пакт не ожидает этот платёж");
        recordDeposit(g, deposit, paymentId, Instant.now());
    }

    // Both callers hold the pact lock and validate the deposit before recording it.
    void recordDeposit(Goal g, Deposit deposit, String paymentId, Instant now) {
        var p = g.getPact();
        deposit.setPaymentId(paymentId);
        change(deposit, DepositStatus.PAID, now);
        if (!InvitationService.firstDeadline(g).isAfter(now)) cancel(g, now);
        else if (p.getMembers().stream().allMatch(m -> m.getDeposit().getStatus() == DepositStatus.PAID)) {
            p.setStatus(PactStatus.ACTIVE);
            g.setUpdatedAt(now);
        }
    }

    public void settled(Long pactId, Long user, Long depositId, BigDecimal amount, String paymentId,
                        DepositStatus result) {
        var g = goals.lockPact(pactId).orElseThrow(DomainError::missing);
        var d = g.getPact().member(user).orElseThrow(DomainError::forbidden).getDeposit();
        if (d == null || d.isDemo() || !d.getId().equals(depositId) || d.getAmount().compareTo(amount) != 0
                || paymentId == null || !paymentId.equals(d.getPaymentId()))
            throw invalid("paymentId", "Операция не соответствует залогу");
        if (d.getStatus() == result) return;
        if ((result == DepositStatus.REFUNDED && d.getStatus() == DepositStatus.REFUND_PENDING)
                || (result == DepositStatus.TRANSFERRED_TO_CHARITY && d.getStatus() == DepositStatus.CHARITY_TRANSFER_PENDING))
            change(d, result, Instant.now());
        else throw conflict("INVALID_SETTLEMENT", "Операция не соответствует статусу залога");
    }

    public void tick(Long id, Instant now) {
        var g = goals.lockPact(id).orElseThrow(DomainError::missing);
        advance(g, now);
    }

    void advance(Goal g, Instant now) {
        var p = g.getPact();
        if (p.getStatus() == PactStatus.FORMING && !InvitationService.firstDeadline(g).isAfter(now)) {
            invitations.dismiss(g);
            cancel(g, now);
            return;
        }
        if (p.getStatus() == PactStatus.AWAITING_DEPOSITS && !InvitationService.firstDeadline(g).isAfter(now)) {
            cancel(g, now);
            return;
        }
        if (p.getStatus() != PactStatus.ACTIVE) return;
        for (var c : p.getReports()) {
            if (c.getStatus() == ReportStatus.PENDING && !c.getAutoApproveAt().isAfter(now)) {
                c.setStatus(ReportStatus.AUTO_APPROVED);
                c.setResolvedAt(c.getAutoApproveAt());
            }
        }

        // A timely submission keeps its full review window even after the milestone deadline.
        p.setNextCheckAt(null);
        for (var m : p.getMembers()) {
            if (m.getStatus() != MemberStatus.ACTIVE) continue;
            boolean complete = true;
            List<Milestone> stages = g.getMilestones().isEmpty() ? Collections.singletonList(null) : g.getMilestones();
            for (var stage : stages) {
                var latest = latest(p, m, stage);
                if (latest != null && latest.approved()) continue;
                complete = false;
                if (latest != null && latest.getStatus() == ReportStatus.PENDING) {
                    schedule(p, latest.getAutoApproveAt());
                    continue;
                }
                var deadline = stage == null ? g.getDeadline() : stage.getDeadline();
                if (!deadline.isAfter(now) || (latest != null && latest.getAttempt() >= 3)) {
                    m.setStatus(MemberStatus.FAILED);
                    change(m.getDeposit(), DepositStatus.CHARITY_TRANSFER_PENDING, now);
                    break;
                }
                schedule(p, deadline);
            }
            if (complete) m.setStatus(MemberStatus.COMPLETED);
        }
        if (p.getMembers().stream().noneMatch(m -> m.getStatus() == MemberStatus.ACTIVE)) finish(g, now);
    }

    static CheckIn latest(Pact p, Member member, Milestone stage) {
        return p.getReports().stream().filter(c -> c.getMember().getId().equals(member.getId()))
                .filter(c -> stage == null ? c.getMilestone() == null :
                        c.getMilestone() != null && c.getMilestone().getId().equals(stage.getId()))
                .findFirst().orElse(null);
    }

    static void schedule(Pact pact, Instant at) {
        if (pact.getNextCheckAt() == null || pact.getNextCheckAt().isAfter(at)) pact.setNextCheckAt(at);
    }

    private void finish(Goal g, Instant now) {
        var p = g.getPact();
        p.setNextCheckAt(null);
        p.setStatus(PactStatus.COMPLETED);
        boolean success = p.getMembers().stream().allMatch(m -> m.getStatus() == MemberStatus.COMPLETED);
        g.setStatus(success ? GoalStatus.COMPLETED : GoalStatus.CANCELLED);
        g.setUpdatedAt(now);
        // Share profile write locks with Kafka and PATCH. Always acquire them in the same order.
        if (success) p.getMembers().stream().map(m -> Math.floorMod(m.getProfile().getId(), 64))
                .distinct().sorted().forEach(locks::lock);
        for (var m : p.getMembers()) {
            if (m.getStatus() != MemberStatus.COMPLETED) continue;
            change(m.getDeposit(), DepositStatus.REFUND_PENDING, now);
            if (success) {
                em.persist(new PactReward(m.getId(), p.getRewardCoins(), now));
                profiles.reward(m.getProfile().getId(), p.getRewardCoins());
            }
        }
    }

    void cancel(Goal g, Instant now) {
        g.setStatus(GoalStatus.CANCELLED);
        g.setUpdatedAt(now);
        g.getPact().setStatus(PactStatus.CANCELLED);
        g.getPact().setNextCheckAt(null);
        for (var m : g.getPact().getMembers()) {
            m.setStatus(MemberStatus.LEFT);
            var d = m.getDeposit();
            if (d != null)
                change(d, d.getStatus() == DepositStatus.PAID ? DepositStatus.REFUND_PENDING : DepositStatus.FAILED, now);
        }
    }

    private void change(Deposit d, DepositStatus status, Instant now) {
        d.setStatus(status);
        d.setPublished(false);
        d.setUpdatedAt(now);
    }
}
