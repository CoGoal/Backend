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
import java.math.BigDecimal;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GoalService {
    private final GoalRepository goals;
    private final UserProfileRepository profiles;
    private final CategoryRepository categories;
    private final CharityRepository charities;
    private final InvitationService invitations;
    @Value("${app.pact.reward-coins:100}") private int reward;

    public List<CategoryView> categories() {
        return categories.findAll(Sort.by("id")).stream().map(PactViews::category).toList();
    }

    public List<CharityView> charities() {
        return charities.findByActiveTrueOrderById().stream().map(PactViews::charity).toList();
    }

    public Stats stats(Long id) {
        long completed = goals.countResults(id, MemberStatus.COMPLETED);
        long failed = goals.countResults(id, MemberStatus.FAILED);
        return new Stats(completed, goals.countActive(id), failed, completed + failed);
    }

    public PublicProfile profile(String username) {
        var u = profiles.findByUsernameKey(username.toLowerCase(Locale.ROOT)).orElseThrow(DomainError::missing);
        return new PublicProfile(u.getUsername(), u.getName(), u.getAvatarUrl(), null, List.of(),
                stats(u.getId()), u.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate());
    }

    public Results<GoalCard> feed(Long user, Long category, String term, Integer withinDays, String depositRange,
                                  Order order, int number, int size) {
        if (withinDays != null && (withinDays < 1 || withinDays > 3650)) throw invalid("withinDays", "Укажите от 1 до 3650 дней");
        if (depositRange != null && !Set.of("low", "medium", "high").contains(depositRange))
            throw invalid("depositRange", "Неизвестный диапазон залога");
        var now = Instant.now();
        var until = withinDays == null ? null : now.plusSeconds(86400L * withinDays);
        Sort sort = switch (order) {
            case deadline_asc -> Sort.by("deadline");
            case deadline_desc -> Sort.by("deadline").descending();
            case created_desc -> Sort.by("createdAt").descending();
        };
        return Results.of(goals.feed(user, category, term.trim(), now, until, depositRange,
                page(number, size, sort.and(Sort.by("id")))).map(g -> PactViews.card(g, user)));
    }

    public Results<GoalCard> mine(Long user, GoalStatus status, int number, int size) {
        return Results.of(goals.mine(user, status, page(number, size, Sort.by("id").descending())).map(g -> PactViews.card(g, user)));
    }

    public GoalView get(Long user, Long id) {
        var g = goals.findById(id).filter(goal -> !goal.isDeleted()).orElseThrow(DomainError::missing);
        if ((g.getVisibility() != Visibility.PUBLIC || g.getPact().getStatus() != PactStatus.FORMING)
                && g.getPact().member(user).isEmpty()
                && !invitations.invited(g, user)) throw forbidden();
        return PactViews.goal(g, user);
    }

    @Transactional
    public GoalView create(Long user, CreateGoalRequest input) {
        var author = profiles.findById(user).orElseThrow(DomainError::noProfile);
        var pact = new Pact();
        pact.setRewardCoins(reward);
        pact.setParticipantLimit(input.participantLimit() == null ? 2 : input.participantLimit());
        var g = new Goal();
        g.setPact(pact);
        g.setAuthor(author);
        g.setCreatedAt(Instant.now());
        g.setUpdatedAt(g.getCreatedAt());
        g.setTitle(input.title().strip());
        g.setDescription(input.description());
        g.setDeadline(input.deadline());
        g.setCategory(category(input.categoryId()));
        g.setCharity(charity(input.charityId()));
        g.setDepositAmount(amount(input.depositAmount()));
        if (input.milestones() != null) input.milestones().forEach(m -> add(g, m));
        InvitationService.join(pact, author);
        goals.saveAndFlush(g);
        if (input.inviteUsername() != null) invitations.send(g, input.inviteUsername());
        return PactViews.goal(g, user);
    }

    @Transactional
    public GoalView update(Long user, Long id, UpdateGoalRequest input) {
        var g = editable(user, id);
        if (input.title() != null) {
            if (input.title().isBlank()) throw invalid("title", "Укажите название");
            g.setTitle(input.title().strip());
        }
        if (input.description() != null) g.setDescription(input.description());
        if (input.categoryId() != null) g.setCategory(category(input.categoryId()));
        if (input.charityId() != null) g.setCharity(charity(input.charityId()));
        if (input.depositAmount() != null) g.setDepositAmount(amount(input.depositAmount()));
        if (input.deadline() != null) {
            g.setDeadline(input.deadline());
            g.getMilestones().forEach(m -> validateDeadline(g, m.getDeadline()));
        }
        return PactViews.goal(g, user);
    }

    @Transactional
    public void delete(Long user, Long id) {
        var g = owned(user, id);
        if (!g.editable() && g.getPact().getStatus() != PactStatus.COMPLETED
                && g.getPact().getStatus() != PactStatus.CANCELLED)
            throw conflict("GOAL_HAS_ACTIVE_PACT", "Чтобы удалить цель, сначала завершите или расторгните пакт");
        invitations.dismiss(g);
        g.setDeleted(true);
    }

    @Transactional
    public MilestoneView saveStage(Long user, Long id, Long stageId, MilestoneInput input) {
        var g = editable(user, id);
        var m = stageId == null ? add(g, input) : fill(stage(g, stageId), input);
        goals.flush();
        return PactViews.stage(m, user);
    }

    @Transactional
    public void deleteStage(Long user, Long id, Long stageId) {
        var g = editable(user, id);
        g.getMilestones().remove(stage(g, stageId));
    }

    static Milestone stage(Goal g, Long id) {
        return g.getMilestones().stream().filter(m -> m.getId().equals(id)).findFirst().orElseThrow(DomainError::missing);
    }

    private Goal owned(Long user, Long id) {
        var g = goals.lockGoal(id).orElseThrow(DomainError::missing);
        if (!g.getAuthor().getId().equals(user)) throw forbidden();
        return g;
    }

    private Goal editable(Long user, Long id) {
        var g = owned(user, id);
        if (!g.editable()) throw conflict("GOAL_LOCKED_BY_PACT", "Другие участники уже приняли условия пакта");
        g.setUpdatedAt(Instant.now());
        return g;
    }

    private Category category(Long id) {
        return categories.findById(id).orElseThrow(() -> invalid("categoryId", "Категория не найдена"));
    }

    private Charity charity(Long id) {
        return charities.findById(id).filter(Charity::isActive)
                .orElseThrow(() -> invalid("charityId", "Фонд недоступен"));
    }

    private BigDecimal amount(String value) {
        var sum = new BigDecimal(value);
        if (sum.signum() <= 0) throw invalid("depositAmount", "Залог должен быть больше нуля");
        return sum;
    }

    private Milestone add(Goal g, MilestoneInput input) {
        var m = new Milestone();
        m.setGoal(g);
        g.getMilestones().add(m);
        return fill(m, input);
    }

    private Milestone fill(Milestone m, MilestoneInput input) {
        validateDeadline(m.getGoal(), input.deadline());
        m.setTitle(input.title().strip());
        m.setDescription(input.description());
        m.setDeadline(input.deadline());
        return m;
    }

    private void validateDeadline(Goal g, Instant deadline) {
        if (deadline.isAfter(g.getDeadline())) throw invalid("deadline", "Этап должен завершиться не позже цели");
    }
}
