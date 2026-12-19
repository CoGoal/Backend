package edu.stankin.cogoalmain.pojo.dto;

import edu.stankin.cogoalmain.db.entity.States.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class GoalApi {
    private GoalApi() {}
    public enum Direction { incoming, outgoing }
    public enum Order { deadline_asc, deadline_desc, created_desc }
    public enum Decision { APPROVED, REJECTED }

    public record CreateGoalRequest(
            @NotBlank @Size(max=200) String title, @Size(max=5000) String description,
            @NotNull Long categoryId, @NotNull @Future Instant deadline,
            @NotNull @Pattern(regexp="[0-9]{1,17}\\.[0-9]{2}") String depositAmount,
            @NotNull Long charityId, List<@NotNull @Valid MilestoneInput> milestones,
            @Size(max=32) String inviteUsername, @Min(2) @Max(5) Integer participantLimit) {}

    public record UpdateGoalRequest(
            @Size(max=200) String title, @Size(max=5000) String description, Long categoryId,
            @Future Instant deadline, @Pattern(regexp="[0-9]{1,17}\\.[0-9]{2}") String depositAmount,
            Long charityId) {}
    public record MilestoneInput(@NotBlank @Size(max=200) String title, @Size(max=2000) String description,
                                 @NotNull @Future Instant deadline) {}
    public record InviteRequest(@NotBlank @Size(max=32) String username) {}
    public record JoinRequest(@Size(max=500) String message) {}
    public record DeclineRequest(@Size(max=500) String reason) {}
    public record MessageInput(@NotBlank @Size(max=2000) String text) {}
    public record ProofInput(@NotNull ProofType type, @Size(max=2048) String fileUrl,
                             @Size(max=2048) String externalUrl, @Size(max=2000) String description) {}
    public record CreateCheckInRequest(Long milestoneId, @Size(max=2000) String comment,
                                       @NotNull @Size(min=1,max=10) List<@NotNull @Valid ProofInput> proofs) {}
    public record CreateReviewRequest(@NotNull Decision status, @Size(max=2000) String comment) {}

    public record Results<T>(List<T> items, int page, int size, long totalItems, int totalPages) {
        public static <T> Results<T> of(org.springframework.data.domain.Page<T> data) {
            return new Results<>(data.getContent(), data.getNumber(), data.getSize(),
                    data.getTotalElements(), data.getTotalPages());
        }
    }
    public record UserShort(Long id, String username, String name, String avatarUrl) {}
    public record Stats(long completedGoals, long activePacts, long failedGoals, long completedPacts) {}
    public record PublicProfile(String username, String name, String avatarUrl, Object activeItem,
                                List<Object> achievements, Stats stats, LocalDate memberSince) {}
    public record CategoryView(Long id, String name, String description) {}
    public record CharityView(Long id, String name, String description, String websiteUrl) {}
    public record MilestoneView(Long id, String title, String description, Instant deadline,
                                String status, Instant completedAt) {}
    public record GoalCard(Long id, String title, CategoryView category, UserShort author, Instant deadline,
                           String depositAmount, int milestonesCount, int participantsCount,
                           GoalStatus status, Visibility visibility, int participantLimit,
                           String description, Instant createdAt, Long pactId, PactStatus pactStatus,
                           List<String> partners, long milestonesDone) {}
    public record GoalView(Long id, String title, String description, CategoryView category, UserShort author,
                           Instant deadline, String depositAmount, CharityView charity, GoalStatus status,
                           Visibility visibility, List<MilestoneView> milestones, Long pactId, boolean editable,
                           Instant createdAt, Instant updatedAt, int participantLimit) {}
    public record InvitationView(Long id, Kind kind, InvitationStatus status, UserShort from, UserShort to,
                                 GoalView goal, Long pactId, String message, Instant createdAt, Instant expiresAt) {}
    public record Participant(Long participantId, UserShort user, boolean isAuthor, MemberStatus status,
                              DepositStatus depositStatus, String depositStatusLabel,
                              long completedMilestones, Instant joinedAt) {}
    public record PactSummary(Long id, GoalCard goal, PactStatus status, List<UserShort> participants,
                              Instant nextDeadline, DepositStatus myDepositStatus, long pendingReviewsCount,
                              MemberStatus myStatus, long myCompletedMilestones) {}
    public record FinancialTerms(String depositAmount, String currency, CharityView charity, int rewardCoins) {}
    public record TerminationState(boolean canTerminate, List<Long> votedParticipantIds, int requiredVotes) {}
    public record PactDetails(Long id, PactStatus status, GoalView goal, List<Participant> participants,
                              FinancialTerms financialTerms, List<CheckInView> recentCheckIns,
                              TerminationState termination, Long myParticipantId, Instant createdAt) {}
    public record DepositView(Long id, Long pactId, String amount, String currency, DepositStatus status,
                              String statusLabel, String nextAction, Instant createdAt, Instant updatedAt,
                              boolean canConfirmDemo) {}
    public record ProofView(Long id, ProofType type, String fileUrl, String externalUrl,
                            String description, Instant uploadedAt) {}
    public record Review(Long id, UserShort reviewer, ReportStatus status, String comment, Instant createdAt) {}
    public record CheckInView(Long id, Long participantId, UserShort author, MilestoneView milestone,
                              int attemptNumber, int attemptsLeft, ReportStatus status, String comment,
                              List<ProofView> proofs, List<Review> reviews, Instant submittedAt,
                              Instant autoApproveAt, boolean canReview) {}
    public record MessageView(Long id, Long pactId, UserShort sender, String text, Instant createdAt) {}
}
