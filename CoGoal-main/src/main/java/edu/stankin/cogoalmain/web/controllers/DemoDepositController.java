package edu.stankin.cogoalmain.web.controllers;

import edu.stankin.cogoalmain.config.DemoDepositMode;
import edu.stankin.cogoalmain.pojo.dto.GoalApi.PactDetails;
import edu.stankin.cogoalmain.service.PactService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Conditional;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@Conditional(DemoDepositMode.class)
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class DemoDepositController {
    private final PactService service;

    @PostMapping("/api/v1/pacts/{pactId}/deposits/me/demo")
    @Operation(summary = "Внести тестовый залог",
            description = "Подтверждает залог текущего участника без списания денег и монет. Последний залог активирует пакт. Только для тестовой среды.")
    public PactDetails confirm(@AuthenticationPrincipal Long user, @PathVariable Long pactId) {
        return service.confirmDemoDeposit(user, pactId);
    }
}
