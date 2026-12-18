package edu.stankin.cogoalauth.web.controllers;

import edu.stankin.cogoalauth.config.OpenApiConfig;
import edu.stankin.cogoalauth.config.security.AuthenticatedUser;
import edu.stankin.cogoalauth.config.security.SecurityConfig;
import edu.stankin.cogoalauth.service.AuthService;
import edu.stankin.cogoalauth.web.dto.auth.ChangePasswordRequest;
import edu.stankin.cogoalauth.web.dto.auth.LoginRequest;
import edu.stankin.cogoalauth.web.dto.auth.RefreshTokenRequest;
import edu.stankin.cogoalauth.web.dto.auth.RegisterRequest;
import edu.stankin.cogoalauth.web.dto.auth.TokenResponse;
import edu.stankin.cogoalauth.web.dto.auth.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(SecurityConfig.API_PREFIX)
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Регистрация, вход и управление сессиями")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "Зарегистрироваться",
            description = "Создаёт аккаунт и выдаёт пару токенов. Профиль создаётся асинхронно.")
    @ResponseStatus(HttpStatus.CREATED)
    public TokenResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @PostMapping("/login")
    @Operation(summary = "Войти в аккаунт",
            description = "Принимает логин или почту и пароль. После пяти неверных попыток вход блокируется на 30 минут.")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Обновить сессию",
            description = "Заменяет refresh-токен новой парой. Повторное использование старого токена отзывает сессию.")
    public TokenResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return authService.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @Operation(summary = "Выйти из аккаунта",
            description = "Отзывает переданный refresh-токен. Повторный запрос также возвращает 204.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    public void logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.refreshToken());
    }

    @PostMapping("/logout-all")
    @Operation(summary = "Выйти на всех устройствах",
            description = "Отзывает все refresh-токены. Выпущенные access-токены действуют до истечения срока.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    public void logoutAll(@AuthenticationPrincipal AuthenticatedUser user) {
        authService.logoutAll(user.id());
    }

    @GetMapping("/me")
    @Operation(summary = "Мой аккаунт",
            description = "Возвращает логин, почту и роли текущего пользователя.")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return authService.me(user.id());
    }

    @PostMapping("/change-password")
    @Operation(summary = "Сменить пароль",
            description = "Проверяет текущий пароль, устанавливает новый и отзывает все refresh-токены.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    public void changePassword(@AuthenticationPrincipal AuthenticatedUser user,
                               @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(user.id(), request);
    }
}
