package ru.university.clothes.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;

import java.security.Principal;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.Cookie;
import ru.university.clothes.dto.ChangePasswordRequest;
import ru.university.clothes.dto.LoginRequest;
import ru.university.clothes.dto.LoginResponse;
import ru.university.clothes.dto.UserLoggedDto;
import ru.university.clothes.service.AuthService;

/**
 * Standalone MockMvc не подключает Spring Security, поэтому @PreAuthorize и фильтры здесь не проверяются:
 * это зона интеграционных тестов (см. ProductCatalogIntegrationTest).
 */
class AuthenticationControllerTest {
    private final AuthService authService = mock(AuthService.class);
    private final Principal principal = () -> "john";
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AuthenticationController(authService)).build();

    @Test
    void loginDelegatesToServiceAndReturnsItsHeadersAndBody() throws Exception {
        when(authService.login(new LoginRequest("john", "secret"))).thenReturn(ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, "access_token=abc")
                .body(new LoginResponse(true, "[ADMIN]")));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"john\",\"password\":\"secret\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, "access_token=abc"))
                .andExpect(jsonPath("$.roles").value("[ADMIN]"));

        verify(authService).login(new LoginRequest("john", "secret"));
    }

    @Test
    void loginPropagatesUnauthorizedFromService() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"john\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"username\":\"\",\"password\":\"x\"}",
            "{\"username\":\"  \",\"password\":\"x\"}",
            "{\"username\":\"john\",\"password\":\"\"}",
            "{\"username\":\"john\"}",
            "{\"password\":\"x\"}",
            "{}",
            "not json"})
    void loginRejectsInvalidBodyBeforeCallingService(String body) throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void loginRejectsMissingBody() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void refreshPassesRefreshTokenCookieToService() throws Exception {
        when(authService.refresh("refresh-value")).thenReturn(ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, "access_token=new")
                .body(new LoginResponse(true, "[ADMIN]")));

        mvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", "refresh-value")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, "access_token=new"))
                .andExpect(jsonPath("$.roles").value("[ADMIN]"));

        verify(authService).refresh("refresh-value");
    }

    @Test
    void refreshWithoutCookiePassesNullAndLetsServiceReject() throws Exception {
        when(authService.refresh(null))
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is invalid"));

        mvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());

        verify(authService).refresh(null);
    }

    @Test
    void ignoresAccessTokenCookieOnRefresh() throws Exception {
        when(authService.refresh(null)).thenReturn(ResponseEntity.ok(new LoginResponse(true, "[]")));

        mvc.perform(post("/api/auth/refresh").cookie(new Cookie("access_token", "access-value")))
                .andExpect(status().isOk());

        verify(authService).refresh(null);
    }

    @Test
    void logoutUsesAuthenticatedUsername() throws Exception {
        when(authService.logout("john")).thenReturn(ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, "access_token=; Max-Age=0")
                .body(new LoginResponse(false, "Logged out successfully")));

        mvc.perform(post("/api/auth/logout").principal(principal))
                .andExpect(status().isOk())
                .andExpect(cookie().value("access_token", ""))
                .andExpect(cookie().maxAge("access_token", 0))
                .andExpect(jsonPath("$.roles").value("Logged out successfully"));

        verify(authService).logout("john");
    }

    @Test
    void infoReturnsLoggedUserData() throws Exception {
        when(authService.getUserLoggedInfo("john"))
                .thenReturn(new UserLoggedDto("john", Set.of("ADMIN"), Set.of("READ")));

        mvc.perform(get("/api/auth/info").principal(principal))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("john"))
                .andExpect(jsonPath("$.role[0]").value("ADMIN"))
                .andExpect(jsonPath("$.permissions[0]").value("READ"));

        verify(authService).getUserLoggedInfo("john");
    }

    @Test
    void infoPropagatesUnauthorizedWhenUserIsGone() throws Exception {
        when(authService.getUserLoggedInfo("john"))
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        mvc.perform(get("/api/auth/info").principal(principal)).andExpect(status().isUnauthorized());
    }

    @Test
    void changePasswordDelegatesToServiceWithUsernameAndRequest() throws Exception {
        var request = new ChangePasswordRequest("old-password", "new-password-1", "new-password-1");
        when(authService.changePassword("john", request)).thenReturn(ResponseEntity.ok("done"));

        mvc.perform(put("/api/auth/change_password").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"old-password","newPassword":"new-password-1",
                                 "confirmPassword":"new-password-1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string("done"));

        verify(authService).changePassword("john", request);
    }

    @Test
    void changePasswordPropagatesBadRequestFromService() throws Exception {
        when(authService.changePassword(any(String.class), any(ChangePasswordRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Passwords do not match"));

        mvc.perform(put("/api/auth/change_password").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"old-password","newPassword":"new-password-1",
                                 "confirmPassword":"different"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // новый пароль короче 8 символов
            "{\"currentPassword\":\"old\",\"newPassword\":\"short\",\"confirmPassword\":\"short\"}",
            "{\"currentPassword\":\"\",\"newPassword\":\"new-password-1\",\"confirmPassword\":\"new-password-1\"}",
            "{\"currentPassword\":\"old\",\"newPassword\":\"\",\"confirmPassword\":\"new-password-1\"}",
            "{\"currentPassword\":\"old\",\"newPassword\":\"new-password-1\",\"confirmPassword\":\"\"}",
            "{\"newPassword\":\"new-password-1\",\"confirmPassword\":\"new-password-1\"}",
            "{}"})
    void changePasswordRejectsInvalidBodyBeforeCallingService(String body) throws Exception {
        mvc.perform(put("/api/auth/change_password").principal(principal)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }
}
