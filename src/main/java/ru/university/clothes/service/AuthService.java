package ru.university.clothes.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.ChangePasswordRequest;
import ru.university.clothes.dto.LoginRequest;
import ru.university.clothes.dto.LoginResponse;
import ru.university.clothes.dto.UserLoggedDto;
import ru.university.clothes.jwt.JwtTokenProvider;
import ru.university.clothes.mapper.UserMapper;
import ru.university.clothes.model.Role;
import ru.university.clothes.model.Token;
import ru.university.clothes.model.TokenType;
import ru.university.clothes.model.User;
import ru.university.clothes.repository.TokenRepository;
import ru.university.clothes.repository.UserRepository;
import ru.university.clothes.util.CookieUtil;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {
    @Value("${app.jwt.access_token.duration.minute}")
    private long accessTokenDurationMinute;
    @Value("${app.jwt.access_token.duration.second}")
    private long accessTokenDurationSecond;
    @Value("${app.jwt.refresh_token.duration.day}")
    private long refreshTokenDurationDay;
    @Value("${app.jwt.refresh_token.duration.second}")
    private long refreshTokenDurationSecond;

    private final UserRepository userRepository;
    private final TokenRepository tokenRepository;
    private final JwtTokenProvider tokenProvider;
    private final CookieUtil cookieUtil;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public ResponseEntity<LoginResponse> login(LoginRequest request) {
        log.debug("Login attempt: username={}", request.username());
        User user = lockUser(request.username());
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        } catch (BadCredentialsException e) {
            log.warn("Login failed: bad credentials, username={}", request.username());
            throw unauthorized("Invalid username or password");
        }

        revokeTokens(user);
        Set<String> roles = roles(user);
        Token access = newAccessToken(user, roles);
        Token refresh = tokenProvider.generateRefreshToken(refreshTokenDurationDay, ChronoUnit.DAYS, user);
        refresh.setUser(user);
        tokenRepository.saveAll(List.of(access, refresh));
        log.info("User logged in: username={}, roles={}", user.getUsername(), roles);

        HttpHeaders headers = new HttpHeaders();
        addAccessCookie(headers, access);
        headers.add(HttpHeaders.SET_COOKIE, cookieUtil.createRefreshTokenCookie(refresh.getValue(), refreshTokenDurationSecond).toString());
        return ResponseEntity.ok().headers(headers).body(new LoginResponse(true, roles.toString()));
    }

    @Transactional
    public ResponseEntity<LoginResponse> refresh(String value) {
        if (!tokenProvider.validateToken(value)) {
            log.warn("Token refresh failed: refresh token is missing, expired or malformed");
            throw unauthorized("Refresh token is invalid");
        }
        User user = lockUser(tokenProvider.getUsernameFromToken(value));
        if (!tokenRepository.existsByValueAndTypeAndDisabledFalse(value, TokenType.REFRESH)) {
            log.warn("Token refresh failed: refresh token is revoked or unknown, username={}", user.getUsername());
            throw unauthorized("Refresh token is invalid");
        }

        Set<String> roles = roles(user);
        Token access = tokenRepository.save(newAccessToken(user, roles));
        log.info("Access token refreshed: username={}", user.getUsername());
        HttpHeaders headers = new HttpHeaders();
        addAccessCookie(headers, access);
        return ResponseEntity.ok().headers(headers).body(new LoginResponse(true, roles.toString()));
    }

    @Transactional
    public ResponseEntity<LoginResponse> logout(String username) {
        revokeTokens(lockUser(username));
        log.info("User logged out: username={}", username);
        SecurityContextHolder.clearContext();
        return ResponseEntity.ok().headers(clearedCookies()).body(new LoginResponse(false, "Logged out successfully"));
    }

    @Transactional
    public ResponseEntity<String> changePassword(String username, ChangePasswordRequest request) {
        if (!request.newPassword().equals(request.confirmPassword())) {
            log.warn("Password change rejected: confirmation does not match, username={}", username);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Passwords do not match");
        }
        User user = lockUser(username);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            log.warn("Password change rejected: current password is incorrect, username={}", username);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        revokeTokens(user);
        log.info("Password changed, all tokens revoked: username={}", username);
        SecurityContextHolder.clearContext();
        return ResponseEntity.ok().headers(clearedCookies()).body("Пароль успешно изменён");
    }

    @Transactional(readOnly = true)
    public UserLoggedDto getUserLoggedInfo(String username) {
        User user = userRepository.findByUsername(username).orElseThrow(() -> {
            log.warn("User info requested for unknown user: username={}", username);
            return unauthorized("User not found");
        });
        return UserMapper.userToUserLoggedDto(user);
    }

    private User lockUser(String username) {
        return userRepository.findByUsernameForUpdate(username).orElseThrow(() -> {
            log.warn("Authentication failed: user not found, username={}", username);
            return unauthorized("Invalid username or password");
        });
    }

    private Set<String> roles(User user) {
        return user.getRoles().stream().map(Role::getAuthority).collect(Collectors.toSet());
    }

    private Token newAccessToken(User user, Set<String> roles) {
        Token access = tokenProvider.generateAccessToken(Map.of("roles", roles),
                accessTokenDurationMinute, ChronoUnit.MINUTES, user);
        access.setUser(user);
        return access;
    }

    private void addAccessCookie(HttpHeaders headers, Token access) {
        headers.add(HttpHeaders.SET_COOKIE,
                cookieUtil.createAccessTokenCookie(access.getValue(), accessTokenDurationSecond).toString());
    }

    private HttpHeaders clearedCookies() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, cookieUtil.deleteAccessTokenCookie().toString());
        headers.add(HttpHeaders.SET_COOKIE, cookieUtil.deleteRefreshTokenCookie().toString());
        return headers;
    }

    private void revokeTokens(User user) {
        tokenRepository.deleteExpired(user.getId(), LocalDateTime.now(ZoneOffset.UTC));
        tokenRepository.disableActive(user.getId());
        log.debug("Tokens revoked: userId={}", user.getId());
    }

    private static ResponseStatusException unauthorized(String detail) {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, detail);
    }
}
