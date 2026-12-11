package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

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

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock
    private UserRepository userRepository;

    @Mock
    private TokenRepository tokenRepository;

    @Mock
    private JwtTokenProvider tokenProvider;

    @Mock
    private CookieUtil cookieUtil;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AuthService service;

    private User user;
    private Token access;
    private Token refresh;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "accessTokenDurationMinute", 15L);
        ReflectionTestUtils.setField(service, "accessTokenDurationSecond", 900L);
        ReflectionTestUtils.setField(service, "refreshTokenDurationDay", 7L);
        ReflectionTestUtils.setField(service, "refreshTokenDurationSecond", 604800L);

        Role admin = mock(Role.class);
        lenient().when(admin.getAuthority()).thenReturn("ROLE_ADMIN");
        user = mock(User.class);
        lenient().when(user.getId()).thenReturn(1L);
        lenient().when(user.getRoles()).thenReturn(Set.of(admin));

        access = mock(Token.class);
        lenient().when(access.getValue()).thenReturn("access-value");
        refresh = mock(Token.class);
        lenient().when(refresh.getValue()).thenReturn("refresh-value");

        // thenAnswer не привязывает тест к конкретному типу, который возвращает CookieUtil
        lenient().when(cookieUtil.createAccessTokenCookie(anyString(), anyLong()))
                .thenAnswer(call -> ResponseCookie.from("access_token", call.<String>getArgument(0)).build());
        lenient().when(cookieUtil.createRefreshTokenCookie(anyString(), anyLong()))
                .thenAnswer(call -> ResponseCookie.from("refresh_token", call.<String>getArgument(0)).build());
        lenient().when(cookieUtil.deleteAccessTokenCookie())
                .thenAnswer(call -> ResponseCookie.from("access_token", "").maxAge(0).build());
        lenient().when(cookieUtil.deleteRefreshTokenCookie())
                .thenAnswer(call -> ResponseCookie.from("refresh_token", "").maxAge(0).build());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void userExists() {
        when(userRepository.findByUsernameForUpdate("john")).thenReturn(Optional.of(user));
    }

    private void accessTokenIsGenerated() {
        when(tokenProvider.generateAccessToken(anyMap(), anyLong(), any(), any(User.class))).thenReturn(access);
    }

    private static void assertUnauthorized(ThrowingCallable call, String reason) {
        assertThatThrownBy(call)
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("401 UNAUTHORIZED")
                .hasMessageContaining(reason);
    }

    private static void assertBadRequest(ThrowingCallable call, String reason) {
        assertThatThrownBy(call)
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("400 BAD_REQUEST")
                .hasMessageContaining(reason);
    }

    // ---- login ----

    @Test
    void loginAuthenticatesRevokesOldTokensAndIssuesNewPair() {
        userExists();
        accessTokenIsGenerated();
        when(tokenProvider.generateRefreshToken(anyLong(), any(), any(User.class))).thenReturn(refresh);

        ResponseEntity<LoginResponse> response = service.login(new LoginRequest("john", "secret"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(new LoginResponse(true, "[ROLE_ADMIN]"));
        assertThat(response.getHeaders().get(HttpHeaders.SET_COOKIE)).hasSize(2)
                .anySatisfy(cookie -> assertThat(cookie).contains("access_token=access-value"))
                .anySatisfy(cookie -> assertThat(cookie).contains("refresh_token=refresh-value"));

        InOrder order = inOrder(authenticationManager, tokenRepository);
        order.verify(authenticationManager).authenticate(new UsernamePasswordAuthenticationToken("john", "secret"));
        order.verify(tokenRepository).deleteExpired(eq(1L), any(LocalDateTime.class));
        order.verify(tokenRepository).disableActive(1L);
        order.verify(tokenRepository).saveAll(List.of(access, refresh));
        verify(access).setUser(user);
        verify(refresh).setUser(user);
        verify(cookieUtil).createAccessTokenCookie("access-value", 900L);
        verify(cookieUtil).createRefreshTokenCookie("refresh-value", 604800L);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    void loginPutsRolesIntoAccessTokenWithConfiguredLifetimes() {
        userExists();
        accessTokenIsGenerated();
        when(tokenProvider.generateRefreshToken(anyLong(), any(), any(User.class))).thenReturn(refresh);

        service.login(new LoginRequest("john", "secret"));

        ArgumentCaptor<Map> claims = ArgumentCaptor.forClass(Map.class);
        verify(tokenProvider).generateAccessToken(claims.capture(), eq(15L), eq(ChronoUnit.MINUTES), eq(user));
        assertThat((Map<String, Object>) claims.getValue()).containsEntry("roles", Set.of("ROLE_ADMIN"));
        verify(tokenProvider).generateRefreshToken(eq(7L), eq(ChronoUnit.DAYS), eq(user));
    }

    @Test
    void loginRejectsWrongPasswordWithoutTouchingTokens() {
        userExists();
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        assertUnauthorized(() -> service.login(new LoginRequest("john", "wrong")), "Invalid username or password");

        verifyNoInteractions(tokenRepository, tokenProvider);
    }

    @Test
    void loginRejectsUnknownUserWithoutAuthenticating() {
        when(userRepository.findByUsernameForUpdate("ghost")).thenReturn(Optional.empty());

        assertUnauthorized(() -> service.login(new LoginRequest("ghost", "secret")), "Invalid username or password");

        verifyNoInteractions(authenticationManager, tokenRepository);
    }

    // ---- refresh ----

    @Test
    void refreshIssuesNewAccessTokenWithoutRotatingRefreshToken() {
        when(tokenProvider.validateToken("refresh-value")).thenReturn(true);
        when(tokenProvider.getUsernameFromToken("refresh-value")).thenReturn("john");
        userExists();
        when(tokenRepository.existsByValueAndTypeAndDisabledFalse("refresh-value", TokenType.REFRESH)).thenReturn(true);
        accessTokenIsGenerated();
        when(tokenRepository.save(access)).thenReturn(access);

        ResponseEntity<LoginResponse> response = service.refresh("refresh-value");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(new LoginResponse(true, "[ROLE_ADMIN]"));
        assertThat(response.getHeaders().get(HttpHeaders.SET_COOKIE)).singleElement()
                .satisfies(cookie -> assertThat(cookie).contains("access_token=access-value"));
        verify(access).setUser(user);
        verify(tokenProvider, never()).generateRefreshToken(anyLong(), any(), any(User.class));
        verify(tokenRepository, never()).disableActive(anyLong());
    }

    @Test
    void refreshRejectsInvalidTokenBeforeLookingUpUser() {
        when(tokenProvider.validateToken("garbage")).thenReturn(false);

        assertUnauthorized(() -> service.refresh("garbage"), "Refresh token is invalid");

        verifyNoInteractions(userRepository, tokenRepository);
    }

    @Test
    void refreshRejectsMissingToken() {
        assertUnauthorized(() -> service.refresh(null), "Refresh token is invalid");

        verifyNoInteractions(userRepository, tokenRepository);
    }

    @Test
    void refreshRejectsRevokedToken() {
        when(tokenProvider.validateToken("refresh-value")).thenReturn(true);
        when(tokenProvider.getUsernameFromToken("refresh-value")).thenReturn("john");
        userExists();
        when(tokenRepository.existsByValueAndTypeAndDisabledFalse("refresh-value", TokenType.REFRESH)).thenReturn(false);

        assertUnauthorized(() -> service.refresh("refresh-value"), "Refresh token is invalid");

        verify(tokenRepository, never()).save(any(Token.class));
    }

    // ---- logout ----

    @Test
    void logoutRevokesTokensClearsContextAndCookies() {
        userExists();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("john", "x"));

        ResponseEntity<LoginResponse> response = service.logout("john");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(new LoginResponse(false, "Logged out successfully"));
        assertThat(response.getHeaders().get(HttpHeaders.SET_COOKIE)).hasSize(2)
                .allSatisfy(cookie -> assertThat(cookie).contains("Max-Age=0"));
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        InOrder order = inOrder(tokenRepository);
        order.verify(tokenRepository).deleteExpired(eq(1L), any(LocalDateTime.class));
        order.verify(tokenRepository).disableActive(1L);
    }

    @Test
    void logoutRejectsUnknownUser() {
        when(userRepository.findByUsernameForUpdate("ghost")).thenReturn(Optional.empty());

        assertUnauthorized(() -> service.logout("ghost"), "Invalid username or password");

        verifyNoInteractions(tokenRepository);
    }

    // ---- changePassword ----

    @Test
    void changePasswordStoresEncodedPasswordAndEndsAllSessions() {
        userExists();
        when(user.getPassword()).thenReturn("stored-hash");
        when(passwordEncoder.matches("old-password", "stored-hash")).thenReturn(true);
        when(passwordEncoder.encode("new-password-1")).thenReturn("new-hash");
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("john", "x"));

        ResponseEntity<String> response = service.changePassword("john",
                new ChangePasswordRequest("old-password", "new-password-1", "new-password-1"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo("Пароль успешно изменён");
        assertThat(response.getHeaders().get(HttpHeaders.SET_COOKIE)).hasSize(2)
                .allSatisfy(cookie -> assertThat(cookie).contains("Max-Age=0"));
        verify(user).setPassword("new-hash");
        verify(tokenRepository).disableActive(1L);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void changePasswordRejectsMismatchBeforeAnyLookup() {
        assertBadRequest(() -> service.changePassword("john",
                new ChangePasswordRequest("old-password", "new-password-1", "different")), "Passwords do not match");

        verifyNoInteractions(userRepository, passwordEncoder, tokenRepository);
    }

    @Test
    void changePasswordRejectsWrongCurrentPassword() {
        userExists();
        when(user.getPassword()).thenReturn("stored-hash");
        when(passwordEncoder.matches("wrong", "stored-hash")).thenReturn(false);

        assertBadRequest(() -> service.changePassword("john",
                new ChangePasswordRequest("wrong", "new-password-1", "new-password-1")), "Current password is incorrect");

        verify(user, never()).setPassword(anyString());
        verifyNoInteractions(tokenRepository);
    }

    @Test
    void changePasswordRejectsUnknownUser() {
        when(userRepository.findByUsernameForUpdate("ghost")).thenReturn(Optional.empty());

        assertUnauthorized(() -> service.changePassword("ghost",
                new ChangePasswordRequest("old", "new-password-1", "new-password-1")), "Invalid username or password");
    }

    // ---- getUserLoggedInfo ----

    @Test
    void getUserLoggedInfoReturnsMappedUser() {
        UserLoggedDto dto = new UserLoggedDto("john", Set.of("ADMIN"), Set.of("READ"));
        when(userRepository.findByUsername("john")).thenReturn(Optional.of(user));

        try (MockedStatic<UserMapper> mapper = mockStatic(UserMapper.class)) {
            mapper.when(() -> UserMapper.userToUserLoggedDto(user)).thenReturn(dto);

            assertThat(service.getUserLoggedInfo("john")).isSameAs(dto);
        }
    }

    @Test
    void getUserLoggedInfoRejectsUnknownUser() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertUnauthorized(() -> service.getUserLoggedInfo("ghost"), "User not found");
    }
}
