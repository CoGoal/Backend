package edu.stankin.cogoalmain.web.controllers;
import edu.stankin.cogoalmain.service.ProfileService;
import edu.stankin.cogoalmain.service.GoalService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.*;
import edu.stankin.cogoalmain.db.entity.UserProfile;
import edu.stankin.cogoalmain.pojo.dto.ProfileUpdate;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@RestController
public class ProfileController {
    private final ProfileService profiles;

    private final GoalService goals;

    public ProfileController(ProfileService profiles, GoalService goals) {
        this.profiles = profiles;
        this.goals = goals;
    }

    @GetMapping("/api/v1/users/me") @SecurityRequirement(name="bearerAuth")
    @Operation(summary = "Мой профиль",
            description = "Возвращает личные данные, баланс и статистику. После регистрации профиль может появиться с задержкой.")
    public ResponseEntity<?> me(@AuthenticationPrincipal Long id) {
        var found = profiles.find(id);
        if (found.isEmpty()) return ResponseEntity.status(404).body(Map.of("code", "PROFILE_PENDING",
            "message", "Профиль ещё создаётся. Повторите запрос позже", "details", List.of()));
        return ResponseEntity.ok(response(found.get()));
    }

    @PatchMapping("/api/v1/users/me") @SecurityRequirement(name="bearerAuth")
    @Operation(summary = "Обновить профиль",
            description = "Меняет имя или аватар. Передайте null в avatarUrl для удаления аватара.")
    public ResponseEntity<?> update(@AuthenticationPrincipal Long id, @Valid @RequestBody ProfileUpdate request) {
        var found = profiles.update(id,request.name,request.avatarUrl,request.avatarPresent);
        if (found.isEmpty()) return ResponseEntity.status(404).body(Map.of("code","PROFILE_PENDING",
            "message","Профиль ещё создаётся. Повторите запрос позже","details",List.of()));

        return ResponseEntity.ok(response(found.get()));
    }

    private Map<String,Object> response(UserProfile profile) {
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("id", profile.getId());
        result.put("username", profile.getUsername());
        result.put("email", profile.getEmail());
        result.put("name", profile.getName());
        result.put("avatarUrl", profile.getAvatarUrl());
        result.put("activeItem", null);
        result.put("coins", profile.getCoins());
        result.put("role", profile.getRole());
        result.put("createdAt", profile.getCreatedAt());
        result.put("achievements", List.of());
        result.put("stats", goals.stats(profile.getId()));
        return result;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<?> conflict() { return ResponseEntity.status(409).body(Map.of("code","PROFILE_CONFLICT",
        "message","Данные профиля уже используются","details",List.of())); }
}
