package edu.stankin.cogoalmain.web.controllers;

import io.swagger.v3.oas.annotations.Operation;
import edu.stankin.cogoalmain.db.entity.States.*;
import edu.stankin.cogoalmain.pojo.dto.GoalApi.*;
import edu.stankin.cogoalmain.service.PactService;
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
public class PactController {
    private final PactService service;

    @GetMapping("/pacts")
    @Operation(summary = "Мои пакты",
            description = "Показывает пакты текущего участника с фильтром по статусу.")
    public Results<PactSummary> list(@AuthenticationPrincipal Long user,
            @RequestParam(required = false) PactStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(user, status, page, size);
    }

    @GetMapping("/pacts/{pactId}")
    @Operation(summary = "Подробности пакта",
            description = "Показывает состав, условия, последние отчёты и голоса за расторжение.")
    public PactDetails get(@AuthenticationPrincipal Long user,
            @PathVariable Long pactId) {
        return service.get(user, pactId);
    }

    @GetMapping("/pacts/{pactId}/deposits/me")
    @Operation(summary = "Мой залог",
            description = "Возвращает сумму, статус залога и подсказку о следующем действии.")
    public DepositView deposit(@AuthenticationPrincipal Long user,
            @PathVariable Long pactId) {
        return service.deposit(user, pactId);
    }

    @PostMapping("/pacts/{pactId}/termination-votes")
    @Operation(summary = "Проголосовать за расторжение",
            description = "При единогласии и отсутствии нарушений пакт расторгается, залоги ожидают возврата.")
    public TerminationState vote(@AuthenticationPrincipal Long user,
            @PathVariable Long pactId) {
        return service.vote(user, pactId, true);
    }

    @DeleteMapping("/pacts/{pactId}/termination-votes")
    @Operation(summary = "Отозвать голос",
            description = "Снимает голос за расторжение действующего пакта.")
    public TerminationState withdraw(@AuthenticationPrincipal Long user,
            @PathVariable Long pactId) {
        return service.vote(user, pactId, false);
    }

    @GetMapping("/pacts/{pactId}/messages")
    @Operation(summary = "История чата",
            description = "Возвращает сообщения по порядку. Для подгрузки используйте один курсор before или after.")
    public List<MessageView> messages(@AuthenticationPrincipal Long user,
            @PathVariable Long pactId,
            @RequestParam(required = false) Long before,
            @RequestParam(required = false) Long after,
            @RequestParam(defaultValue = "50") int limit) {
        return service.messages(user, pactId, before, after, limit);
    }

    @PostMapping("/pacts/{pactId}/messages")
    @Operation(summary = "Отправить сообщение",
            description = "Публикует текст до 2000 символов в чате участников пакта.")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageView post(@AuthenticationPrincipal Long user,
            @PathVariable Long pactId,
            @Valid @RequestBody MessageInput input) {
        return service.post(user, pactId, input);
    }

    @GetMapping("/pacts/{pactId}/checkins")
    @Operation(summary = "Отчёты пакта",
            description = "Возвращает историю с фильтрами по этапу, участнику и статусу проверки.")
    public Results<CheckInView> history(@AuthenticationPrincipal Long user,
            @PathVariable Long pactId,
            @RequestParam(required = false) Long milestoneId,
            @RequestParam(required = false) Long participantId,
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.history(user, pactId, milestoneId, participantId, status, page, size);
    }

    @PostMapping("/pacts/{pactId}/checkins")
    @Operation(summary = "Отправить отчёт",
            description = "Участник прикладывает доказательства по этапу или всей цели. Доступно до трёх попыток.")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckInView submit(@AuthenticationPrincipal Long user,
            @PathVariable Long pactId,
            @Valid @RequestBody CreateCheckInRequest input) {
        return service.submit(user, pactId, input);
    }

    @GetMapping("/checkins/{checkinId}")
    @Operation(summary = "Подробности отчёта",
            description = "Показывает доказательства, решение проверяющего и оставшиеся попытки.")
    public CheckInView report(@AuthenticationPrincipal Long user,
            @PathVariable Long checkinId) {
        return service.report(user, checkinId);
    }

    @PostMapping("/checkins/{checkinId}/reviews")
    @Operation(summary = "Проверить отчёт",
            description = "Другой участник принимает или отклоняет отчёт. Для отказа нужна причина.")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckInView review(@AuthenticationPrincipal Long user,
            @PathVariable Long checkinId,
            @Valid @RequestBody CreateReviewRequest input) {
        return service.review(user, checkinId, input);
    }
}
