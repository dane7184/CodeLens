package com.codelens.auth.web;

import com.codelens.common.config.CodeLensProperties;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Builds the refresh-token cookie. It is httpOnly so scripts cannot read it,
 * and scoped to the auth endpoints so it is not sent with ordinary API calls.
 */
@Component
public class RefreshCookieFactory {

    public static final String COOKIE_NAME = "codelens_refresh";
    private static final String COOKIE_PATH = "/api/v1/auth";

    private final CodeLensProperties.RefreshCookie settings;

    public RefreshCookieFactory(CodeLensProperties properties) {
        this.settings = properties.security().refreshCookie();
    }

    public ResponseCookie create(String token, Duration ttl) {
        return base(token).maxAge(ttl).build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(settings.secure())
                .sameSite(settings.sameSite())
                .path(COOKIE_PATH);
    }
}
