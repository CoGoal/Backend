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
import java.time.Duration;

@Service
@RequiredArgsConstructor
@Transactional
public class InvitationService {
    private final GoalRepository goals;
    private final UserProfileRepository profiles;
    private final InvitationRepository invitations;

    public List<InvitationView> list(Long user, Direction direction, InvitationStatus status) {
        var found = direction == Direction.incoming
                ? invitations.findByRecipientIdAndStatusOrderByIdDesc(user, status)
                : invitations.findBySenderIdAndStatusOrderByIdDesc(user, status);
        return found.stream().filter(i -> !i.getGoal().isDeleted()).map(i -> PactViews.invitation(i, user)).toList();
    }

    public InvitationView get(Long user, Long id) {
        var i = invitations.findById(id).filter(a -> !a.getGoal().isDeleted()).orElseThrow(DomainError::missing);
        if (!i.getSender().getId().equals(user) && !i.getRecipient().getId().equals(user)) throw forbidden();
        return PactViews.invitation(i, user);
    }

    public InvitationView invite(Long user, Long goalId, String username) {
        return PactViews.invitation(send(owned(user, goalId), username), user);
    }

    Invitation send(Goal g, String username) {
        var recipient = profiles.findByUsernameKey(username.strip().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new DomainError(org.springframework.http.HttpStatus.NOT_FOUND,
                        "USER_NOT_FOUND", "Пользователь с таким логином не найден", "inviteUsername"));
        var invitation = create(g, recipient, Kind.INVITE, null);
        g.setVisibility(Visibility.INVITE_PENDING);
        return invitation;
    }

    public InvitationView request(Long user, Long goalId, String message) {
        var g = goals.lockGoal(goalId).orElseThrow(DomainError::missing);
        if (g.getVisibility() != Visibility.PUBLIC) throw conflict("GOAL_HIDDEN", "Цель недоступна для откликов");
        var profile = profiles.findById(user).orElseThrow(DomainError::noProfile);
        return PactViews.invitation(create(g, profile, Kind.JOIN_REQUEST, message), user);
    }

    private Invitation create(Goal g, UserProfile candidate, Kind kind, String message) {
        checkOpen(g);
        if (g.getPact().member(candidate.getId()).isPresent() || pending(g).stream()
                .anyMatch(i -> candidate(i).getId().equals(candidate.getId())))
            throw conflict("ALREADY_PARTICIPATING", "Пользователь уже участвует или ожидает ответа");
        var i = new Invitation();
        i.setGoal(g);
        i.setKind(kind);
        i.setMessage(message);
        i.setSender(kind == Kind.INVITE ? g.getAuthor() : candidate);
        i.setRecipient(kind == Kind.INVITE ? candidate : g.getAuthor());
        i.setCreatedAt(Instant.now());
        i.setExpiresAt(i.getCreatedAt().plus(Duration.ofHours(48)));
        g.setUpdatedAt(i.getCreatedAt());
        return invitations.save(i);
    }

    public GoalView publish(Long user, Long goalId) {
        var g = owned(user, goalId);
        checkOpen(g);
        if (hasInvites(g)) throw conflict("INVITATION_PENDING", "Дождитесь ответа или отзовите приглашение");
        g.setVisibility(Visibility.PUBLIC);
        g.setUpdatedAt(Instant.now());
        return PactViews.goal(g, user);
    }

    public void decline(Long user, Long id, String reason, boolean cancel) {
        var i = decision(user, id, cancel);
        i.setStatus(InvitationStatus.DECLINED);
        i.setReason(reason);
        i.getGoal().setUpdatedAt(Instant.now());
    }

    public PactDetails accept(Long user, Long id) {
        var i = decision(user, id, false);
        var g = i.getGoal();
        checkOpen(g);
        var p = g.getPact();
        var candidate = candidate(i);
        if (p.member(candidate.getId()).isPresent()) throw conflict("ALREADY_PARTICIPATING", "Уже в пакте");
        i.setStatus(InvitationStatus.ACCEPTED);
        join(p, candidate);
        p.setNextCheckAt(firstDeadline(g));
        g.setUpdatedAt(Instant.now());
        if (p.getMembers().size() == p.getParticipantLimit()) {
            close(g);
        } else if (i.getKind() == Kind.INVITE && !hasInvites(g)) {
            g.setVisibility(Visibility.PUBLIC);
        }
        goals.flush();
        return PactViews.details(g, p.member(user).orElseThrow());
    }

    public PactDetails finish(Long user, Long pactId) {
        var g = goals.lockPact(pactId).filter(goal -> !goal.isDeleted()).orElseThrow(DomainError::missing);
        if (!g.getAuthor().getId().equals(user)) throw forbidden();
        checkOpen(g);
        if (g.getPact().getMembers().size() < 2) throw conflict("NO_PARTNER", "Сначала найдите напарника");
        close(g);
        return PactViews.details(g, g.getPact().member(user).orElseThrow());
    }

    private void close(Goal g) {
        dismiss(g);
        g.setVisibility(Visibility.IN_PACT);
        g.setUpdatedAt(Instant.now());
        var p = g.getPact();
        p.setStatus(PactStatus.AWAITING_DEPOSITS);
        p.setNextCheckAt(firstDeadline(g));
        for (var m : p.getMembers()) {
            var deposit = new Deposit();
            deposit.setAmount(g.getDepositAmount());
            deposit.setCreatedAt(g.getUpdatedAt());
            deposit.setUpdatedAt(g.getUpdatedAt());
            m.setDeposit(deposit);
        }
    }

    static Instant firstDeadline(Goal g) {
        return g.getMilestones().stream().map(Milestone::getDeadline).min(Comparator.naturalOrder()).orElse(g.getDeadline());
    }

    static void join(Pact p, UserProfile u) {
        var m = new Member();
        m.setProfile(u);
        m.setPact(p);
        m.setJoinedAt(Instant.now());
        p.getMembers().add(m);
    }

    private Invitation decision(Long user, Long id, boolean cancel) {
        // Read only the key before the lock. Load the decision and roster after any concurrent commit.
        var key = invitations.goalId(id).orElseThrow(DomainError::missing);
        goals.lockGoal(key).orElseThrow(DomainError::missing);
        var i = invitations.lockDecision(id).orElseThrow(DomainError::missing);
        if (!(cancel ? i.getSender() : i.getRecipient()).getId().equals(user)) throw forbidden();
        if (i.getStatus() != InvitationStatus.PENDING || !i.getExpiresAt().isAfter(Instant.now()))
            throw conflict("INVITATION_CLOSED", "Приглашение обработано или срок ответа истёк");
        return i;
    }

    private Goal owned(Long user, Long id) {
        var g = goals.lockGoal(id).orElseThrow(DomainError::missing);
        if (!g.getAuthor().getId().equals(user)) throw forbidden();
        return g;
    }

    private void checkOpen(Goal g) {
        if (g.getPact().getStatus() != PactStatus.FORMING || !firstDeadline(g).isAfter(Instant.now()))
            throw conflict("RECRUITMENT_CLOSED", "Набор участников завершён");
    }

    private UserProfile candidate(Invitation i) {
        return i.getKind() == Kind.INVITE ? i.getRecipient() : i.getSender();
    }

    private List<Invitation> pending(Goal g) {
        return invitations.findByGoalAndStatus(g, InvitationStatus.PENDING);
    }

    private boolean hasInvites(Goal g) {
        return pending(g).stream().anyMatch(i -> i.getKind() == Kind.INVITE);
    }

    boolean invited(Goal g, Long user) {
        return pending(g).stream().anyMatch(i -> i.getRecipient().getId().equals(user)
                && i.getExpiresAt().isAfter(Instant.now()));
    }

    void dismiss(Goal g) {
        pending(g).forEach(i -> i.setStatus(InvitationStatus.DECLINED));
    }

    public int expire(Instant now) {
        return invitations.expire(now);
    }
}
