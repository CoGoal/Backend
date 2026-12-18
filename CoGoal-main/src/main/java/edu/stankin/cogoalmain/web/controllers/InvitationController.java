package edu.stankin.cogoalmain.web.controllers;

import io.swagger.v3.oas.annotations.Operation;
import edu.stankin.cogoalmain.db.entity.States.*;
import edu.stankin.cogoalmain.pojo.dto.GoalApi.*;
import edu.stankin.cogoalmain.service.InvitationService;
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
public class InvitationController {
    private final InvitationService service;

    @PostMapping("/goals/{goalId}/invitations")
    @Operation(summary = "Пригласить напарника",
            description = "Отправляет приглашение по логину и скрывает цель из общей ленты.")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationView invite(@AuthenticationPrincipal Long user,
            @PathVariable Long goalId,
            @Valid @RequestBody InviteRequest input) {
        return service.invite(user, goalId, input.username());
    }

    @PostMapping("/goals/{goalId}/join-requests")
    @Operation(summary = "Откликнуться на цель",
            description = "Отправляет автору заявку на участие с необязательным сообщением.")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationView request(@AuthenticationPrincipal Long user,
            @PathVariable Long goalId,
            @Valid @RequestBody(required = false) JoinRequest input) {
        return service.request(user, goalId, input == null ? null : input.message());
    }

    @PostMapping("/goals/{goalId}/publish")
    @Operation(summary = "Вернуть цель в ленту",
            description = "Публикует цель, если набор открыт и личных приглашений в ожидании нет.")
    public GoalView publish(@AuthenticationPrincipal Long user,
            @PathVariable Long goalId) {
        return service.publish(user, goalId);
    }

    @GetMapping("/invitations")
    @Operation(summary = "Приглашения и отклики",
            description = "Показывает входящие или исходящие заявки с фильтром по статусу.")
    public List<InvitationView> list(@AuthenticationPrincipal Long user,
            @RequestParam Direction direction,
            @RequestParam(defaultValue = "PENDING") InvitationStatus status) {
        return service.list(user, direction, status);
    }

    @GetMapping("/invitations/{invitationId}")
    @Operation(summary = "Подробности приглашения",
            description = "Отправитель и получатель могут посмотреть условия и срок ответа.")
    public InvitationView get(@AuthenticationPrincipal Long user,
            @PathVariable Long invitationId) {
        return service.get(user, invitationId);
    }

    @PostMapping("/invitations/{invitationId}/accept")
    @Operation(summary = "Принять заявку",
            description = "Добавляет напарника. Когда все места заняты, начинается ожидание залогов.")
    public PactDetails accept(@AuthenticationPrincipal Long user,
            @PathVariable Long invitationId) {
        return service.accept(user, invitationId);
    }

    @PostMapping("/invitations/{invitationId}/decline")
    @Operation(summary = "Отклонить заявку",
            description = "Получатель отказывает в участии и при желании указывает причину.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decline(@AuthenticationPrincipal Long user,
            @PathVariable Long invitationId,
            @Valid @RequestBody(required = false) DeclineRequest input) {
        service.decline(user, invitationId, input == null ? null : input.reason(), false);
    }

    @PostMapping("/invitations/{invitationId}/cancel")
    @Operation(summary = "Отозвать заявку",
            description = "Отменяет собственное приглашение или отклик до ответа получателя.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@AuthenticationPrincipal Long user,
            @PathVariable Long invitationId) {
        service.decline(user, invitationId, null, true);
    }

    @PostMapping("/pacts/{pactId}/close-recruitment")
    @Operation(summary = "Завершить набор",
            description = "Автор закрывает набор с хотя бы одним напарником. Создаются залоги для всех участников.")
    public PactDetails finish(@AuthenticationPrincipal Long user,
            @PathVariable Long pactId) {
        return service.finish(user, pactId);
    }
}
