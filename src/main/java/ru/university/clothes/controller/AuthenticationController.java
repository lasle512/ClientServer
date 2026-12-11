package ru.university.clothes.controller;

import java.security.Principal;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.ChangePasswordRequest;
import ru.university.clothes.dto.LoginRequest;
import ru.university.clothes.dto.LoginResponse;
import ru.university.clothes.dto.UserLoggedDto;
import ru.university.clothes.service.AuthService;

@Tag(name = "Authentication", description = "API для аутентификации и управления сессиями")
@SecurityScheme(name = "sessionCookie", type = SecuritySchemeType.APIKEY, in = SecuritySchemeIn.COOKIE,
        paramName = "access_token", description = "Для Swagger сначала выполните POST /api/auth/login. Браузер приложит cookie.")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthenticationController {
    private final AuthService authService;

    @Operation(summary = "Войти", description = "Устанавливает cookies access_token и refresh_token.")
    @ApiResponse(responseCode = "200", description = "Успешная аутентификация")
    @ApiResponse(responseCode = "401", description = "Неверные учётные данные")
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest loginRequest) {
        log.debug("POST /api/auth/login");
        return authService.login(loginRequest);

    }

    @Operation(summary = "Обновление токена", description = "Генерация нового access-токена по refresh-токену")
    @ApiResponse(responseCode = "200", description = "Токен успешно обновлен")
    @ApiResponse(responseCode = "401", description = "Refresh-токен отсутствует или недействителен")
    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refreshToken(
            @Parameter(hidden = true) @CookieValue(name = "refresh_token", required = false) String refreshToken) {
        log.debug("POST /api/auth/refresh: refresh cookie present={}", refreshToken != null);
        return authService.refresh(refreshToken);
    }

    @Operation(summary = "Выйти", security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "200", description = "Сессия завершена")
    @ApiResponse(responseCode = "401", description = "Неавторизованный доступ")
    @PostMapping("/logout")
    public ResponseEntity<LoginResponse> logout(Principal principal) {
        log.debug("POST /api/auth/logout: user={}", principal.getName());
        return authService.logout(principal.getName());
    }

    @Operation(summary = "Информация о пользователе", security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "200", description = "Данные пользователя")
    @ApiResponse(responseCode = "401", description = "Требуется аутентификация")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/info")
    public ResponseEntity<UserLoggedDto> userLoggedInfo(Principal principal) {
        log.debug("GET /api/auth/info: user={}", principal.getName());
        return ResponseEntity.ok(authService.getUserLoggedInfo(principal.getName()));
    }

    @Operation(summary = "Сменить свой пароль", description = "После смены пароля войдите заново.",
            security = @SecurityRequirement(name = "sessionCookie"))
    @PreAuthorize("isAuthenticated()")
    @PutMapping("/change_password")
    public ResponseEntity<String> changePassword(@Valid @RequestBody ChangePasswordRequest request, Principal principal) {
        log.debug("PUT /api/auth/change_password: user={}", principal.getName());
        return authService.changePassword(principal.getName(), request);
    }
}
