package edu.stankin.cogoalmain.service;

import edu.stankin.cogoalmain.db.entity.*;
import edu.stankin.cogoalmain.db.entity.States.*;
import edu.stankin.cogoalmain.pojo.dto.GoalApi.*;
import java.time.Instant;
import java.util.List;
import java.util.Comparator;

final class PactViews {
    private PactViews() {}

    static UserShort user(UserProfile u) {
        return new UserShort(u.getId(), u.getUsername(), u.getName(), u.getAvatarUrl());
    }

    static CategoryView category(Category c) {
        return new CategoryView(c.getId(), c.getName(), c.getDescription());
    }

    static CharityView charity(Charity c) {
        return new CharityView(c.getId(), c.getName(), c.getDescription(), c.getWebsiteUrl());
    }

    static GoalCard card(Goal g, Long viewer) {
        var p = g.getPact();
        boolean member = p.member(viewer).isPresent();
        var partners = member ? p.getMembers().stream().map(Member::getProfile)
                .filter(u -> !u.getId().equals(viewer)).map(UserProfile::getUsername).toList() : List.<String>of();
        long done = member ? p.getReports().stream().filter(c -> c.approved() && c.getMilestone() != null
                && c.getMember().getProfile().getId().equals(viewer)).count() : 0;
        return new GoalCard(g.getId(), g.getTitle(), category(g.getCategory()), user(g.getAuthor()),
                g.getDeadline(), g.getDepositAmount().toPlainString(), g.getMilestones().size(),
                g.getPact().getMembers().size(), g.getStatus(), g.getVisibility(), p.getParticipantLimit(),
                g.getDescription(), g.getCreatedAt(), p.getId(), p.getStatus(), partners, done);
    }

    static GoalView goal(Goal g, Long viewer) {
        var milestones = g.getMilestones().stream().sorted(Comparator.comparing(Milestone::getDeadline))
                .map(m -> stage(m, viewer)).toList();
        return new GoalView(g.getId(), g.getTitle(), g.getDescription(), category(g.getCategory()),
                user(g.getAuthor()), g.getDeadline(), g.getDepositAmount().toPlainString(), charity(g.getCharity()),
                g.getStatus(), g.getVisibility(), milestones, g.getPact().getId(),
                g.getAuthor().getId().equals(viewer) && g.editable(), g.getCreatedAt(), g.getUpdatedAt(),
                g.getPact().getParticipantLimit());
    }

    static MilestoneView stage(Milestone m, Long viewer) {
        var pact = m.getGoal().getPact();
        var latest = pact.getReports().stream().filter(c -> c.getMember().getProfile().getId().equals(viewer)
                && c.getMilestone() != null && c.getMilestone().getId().equals(m.getId())).findFirst().orElse(null);
        boolean done = latest != null && latest.approved();
        boolean failed = pact.member(viewer).map(p -> p.getStatus() == MemberStatus.FAILED).orElse(false);
        String status = done ? "COMPLETED" : failed ? "FAILED" : latest == null ? "PENDING" : "IN_PROGRESS";
        return new MilestoneView(m.getId(), m.getTitle(), m.getDescription(), m.getDeadline(),
                status, done ? latest.getResolvedAt() : null);
    }

    static InvitationView invitation(Invitation i, Long viewer) {
        return new InvitationView(i.getId(), i.getKind(), i.getStatus(), user(i.getSender()), user(i.getRecipient()),
                goal(i.getGoal(), viewer), i.getGoal().getPact().getId(), i.getMessage(), i.getCreatedAt(), i.getExpiresAt());
    }

    static Participant participant(Goal g, Member m) {
        var status = m.getDeposit() == null ? null : m.getDeposit().getStatus();
        long completed = g.getPact().getReports().stream().filter(c -> c.getMember().getId().equals(m.getId())
                && c.getMilestone() != null && c.approved()).count();
        return new Participant(m.getId(), user(m.getProfile()), m.getProfile().getId().equals(g.getAuthor().getId()),
                m.getStatus(), status, status == null ? null : status.label, completed, m.getJoinedAt());
    }

    static PactDetails details(Goal g, Member me) {
        var p = g.getPact();
        Long viewer = me.getProfile().getId();
        return new PactDetails(p.getId(), p.getStatus(), goal(g, viewer),
                p.getMembers().stream().map(m -> participant(g, m)).toList(),
                new FinancialTerms(g.getDepositAmount().toPlainString(), "RUB", charity(g.getCharity()), p.getRewardCoins()),
                p.getReports().stream().limit(5).map(c -> report(c, viewer)).toList(),
                termination(g), me.getId(), g.getCreatedAt());
    }

    static PactSummary summary(Goal g, Long viewer) {
        var p = g.getPact();
        var me = p.member(viewer).orElseThrow();
        var next = g.getMilestones().stream().filter(m -> !"COMPLETED".equals(stage(m, viewer).status()))
                .map(Milestone::getDeadline).min(Comparator.naturalOrder()).orElse(g.getDeadline());
        if (me.getStatus() != MemberStatus.ACTIVE) next = null;
        var goal = card(g, viewer);
        return new PactSummary(p.getId(), goal, p.getStatus(),
                p.getMembers().stream().map(m -> user(m.getProfile())).toList(), next,
                me.getDeposit() == null ? null : me.getDeposit().getStatus(),
                p.getReports().stream().filter(c -> canReview(c, viewer)).count(),
                me.getStatus(), goal.milestonesDone());
    }

    static TerminationState termination(Goal g) {
        var members = g.getPact().getMembers();
        boolean allowed = g.getPact().getStatus() == PactStatus.ACTIVE && g.getDeadline().isAfter(Instant.now())
                && members.stream().noneMatch(m -> m.getStatus() == MemberStatus.FAILED);
        return new TerminationState(allowed, members.stream().filter(Member::isVoted).map(Member::getId).toList(),
                members.size());
    }

    static boolean canReview(CheckIn c, Long viewer) {
        return c.getStatus() == ReportStatus.PENDING && c.getPact().getStatus() == PactStatus.ACTIVE
                && c.getAutoApproveAt().isAfter(Instant.now()) && !c.getMember().getProfile().getId().equals(viewer);
    }

    static CheckInView report(CheckIn c, Long viewer) {
        var author = c.getMember().getProfile();
        var proofs = c.getProofs().stream().map(p -> new ProofView(p.getId(), p.getKind(), p.getFileUrl(),
                p.getExternalUrl(), p.getDescription(), c.getSubmittedAt())).toList();
        var reviews = c.getReviewer() == null ? List.<Review>of() : List.of(new Review(c.getId(),
                user(c.getReviewer()), c.getStatus(), c.getReviewNote(), c.getResolvedAt()));
        return new CheckInView(c.getId(), c.getMember().getId(), user(author),
                c.getMilestone() == null ? null : stage(c.getMilestone(), author.getId()),
                c.getAttempt(), 3 - c.getAttempt(), c.getStatus(), c.getNote(), proofs, reviews,
                c.getSubmittedAt(), c.getAutoApproveAt(), canReview(c, viewer));
    }

    static MessageView message(ChatMessage m) {
        return new MessageView(m.getId(), m.getPact().getId(), user(m.getSender()), m.getBody(), m.getCreatedAt());
    }
}
