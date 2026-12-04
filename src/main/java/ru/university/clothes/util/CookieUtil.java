package ru.university.clothes.util;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpCookie;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class CookieUtil {
    @Value("${app.jwt.access_token.cookie_name}")
    private String accessTokenCookieName;
    @Value("${app.jwt.refresh_token.cookie_name}")
    private String refreshTokenCookieName;
    @Value("${app.jwt.cookie.secure:true}")
    private boolean secure;

    public HttpCookie createAccessTokenCookie(String accessToken,
                                              long duration) {
        return cookie(accessTokenCookieName, accessToken, duration);
    }

    public HttpCookie createRefreshTokenCookie(String refreshToken,
                                               long duration) {
        return cookie(refreshTokenCookieName, refreshToken, duration);
    }

    public HttpCookie deleteAccessTokenCookie() {
        return cookie(accessTokenCookieName, "", 0);
    }

    public HttpCookie deleteRefreshTokenCookie() {
        return cookie(refreshTokenCookieName, "", 0);
    }

    private ResponseCookie cookie(String name, String value, long duration) {
        return ResponseCookie.from(name, value).maxAge(duration).httpOnly(true).secure(secure)
                .path("/").sameSite(secure ? "None" : "Lax").build();
    }
}
