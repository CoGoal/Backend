package edu.stankin.cogoalmain.web.controllers;

import io.swagger.v3.oas.annotations.Operation;
import edu.stankin.cogoalmain.db.entity.States.*;
import edu.stankin.cogoalmain.pojo.dto.GoalApi.*;
import edu.stankin.cogoalmain.service.GoalService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class GoalController {
    private final GoalService service;

    @GetMapping("/categories")
    @Operation(summary = "Категории целей",
            description = "Возвращает категории для создания цели и фильтрации ленты.")
    public List<CategoryView> categories() {
        return service.categories();
    }

    @GetMapping("/charities")
    @Operation(summary = "Благотворительные фонды",
            description = "Показывает активные фонды для выбора получателя залога.")
    public List<CharityView> charities() {
        return service.charities();
    }

    @GetMapping("/users/{username}")
    @Operation(summary = "Публичный профиль",
            description = "Находит пользователя по логину и возвращает статистику без почты и баланса.")
    public PublicProfile profile(@PathVariable String username) {
        return service.profile(username);
    }

    @GetMapping("/goals")
    @Operation(summary = "Лента целей",
            description = "Показывает открытые цели других авторов с поиском по названию или логину. Фильтры по категории, сроку в днях и залогу (low, medium, high).")
    public Results<GoalCard> feed(@AuthenticationPrincipal Long user,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) Integer withinDays,
            @RequestParam(required = false) String depositRange,
            @RequestParam(defaultValue = "deadline_asc") Order sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.feed(user, categoryId, search, withinDays, depositRange, sort, page, size);
    }

    @GetMapping("/goals/my")
    @Operation(summary = "Мои цели",
            description = "Возвращает страницу целей текущего автора с фильтром по статусу.")
    public Results<GoalCard> mine(@AuthenticationPrincipal Long user,
            @RequestParam(required = false) GoalStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.mine(user, status, page, size);
    }

    @GetMapping("/goals/{goalId}")
    @Operation(summary = "Подробности цели",
            description = "Показывает этапы, автора, условия и возможность редактирования.")
    public GoalView get(@AuthenticationPrincipal Long user,
            @PathVariable Long goalId) {
        return service.get(user, goalId);
    }

    @PostMapping("/goals")
    @Operation(summary = "Создать цель",
            description = "Создаёт цель и пакт на 2–5 человек. Можно сразу добавить этапы и пригласить напарника.")
    @ResponseStatus(HttpStatus.CREATED)
    public GoalView create(@AuthenticationPrincipal Long user,
            @Valid @RequestBody CreateGoalRequest input) {
        return service.create(user, input);
    }

    @PatchMapping("/goals/{goalId}")
    @Operation(summary = "Изменить цель",
            description = "Автор может менять условия до вступления первого напарника.")
    public GoalView update(@AuthenticationPrincipal Long user,
            @PathVariable Long goalId,
            @Valid @RequestBody UpdateGoalRequest input) {
        return service.update(user, goalId, input);
    }

    @DeleteMapping("/goals/{goalId}")
    @Operation(summary = "Удалить цель",
            description = "Автор может удалить цель до вступления напарника или после закрытия пакта.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Long user,
            @PathVariable Long goalId) {
        service.delete(user, goalId);
    }

    @PostMapping("/goals/{goalId}/milestones")
    @Operation(summary = "Добавить этап",
            description = "Добавляет этап с дедлайном не позже срока цели.")
    @ResponseStatus(HttpStatus.CREATED)
    public MilestoneView addStage(@AuthenticationPrincipal Long user,
            @PathVariable Long goalId,
            @Valid @RequestBody MilestoneInput input) {
        return service.saveStage(user, goalId, null, input);
    }

    @PatchMapping("/goals/{goalId}/milestones/{milestoneId}")
    @Operation(summary = "Изменить этап",
            description = "Автор указывает название и срок этапа до вступления первого напарника.")
    public MilestoneView saveStage(@AuthenticationPrincipal Long user,
            @PathVariable Long goalId,
            @PathVariable Long milestoneId,
            @Valid @RequestBody MilestoneInput input) {
        return service.saveStage(user, goalId, milestoneId, input);
    }

    @DeleteMapping("/goals/{goalId}/milestones/{milestoneId}")
    @Operation(summary = "Удалить этап",
            description = "Убирает этап из цели, пока автор остаётся единственным участником.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteStage(@AuthenticationPrincipal Long user,
            @PathVariable Long goalId,
            @PathVariable Long milestoneId) {
        service.deleteStage(user, goalId, milestoneId);
    }
}
