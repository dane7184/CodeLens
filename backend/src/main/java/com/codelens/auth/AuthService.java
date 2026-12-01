package com.codelens.auth;

import com.codelens.auth.dto.AuthResponse;
import com.codelens.auth.dto.LoginRequest;
import com.codelens.auth.dto.RegisterRequest;
import com.codelens.auth.token.JwtService;
import com.codelens.auth.token.RefreshTokenService;
import com.codelens.common.config.CodeLensProperties;
import com.codelens.common.error.ApiException;
import com.codelens.common.ratelimit.RateLimiter;
import com.codelens.user.User;
import com.codelens.user.UserService;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    /** A session: the response body plus the raw refresh token for the cookie. */
    public record Session(AuthResponse response, String refreshToken) {
    }

    private final UserService userService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final RateLimiter rateLimiter;
    private final CodeLensProperties.RateLimit loginLimit;

    public AuthService(
            UserService userService,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            RateLimiter rateLimiter,
            CodeLensProperties properties) {
        this.userService = userService;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.rateLimiter = rateLimiter;
        this.loginLimit = properties.security().loginRateLimit();
    }

    @Transactional
    public Session register(RegisterRequest request, String clientAddress) {
        rateLimiter.acquire("register:" + clientAddress, loginLimit.maxRequests(), loginLimit.window(),
                "Too many sign-up attempts. Please wait and try again.");
        User user = userService.register(request.email(), request.username(), request.password());
        return openSession(user);
    }

    @Transactional
    public Session login(LoginRequest request, String clientAddress) {
        String key = "login:" + clientAddress + ":" + UserService.normalizeEmail(request.email());
        rateLimiter.acquire(key, loginLimit.maxRequests(), loginLimit.window(),
                "Too many sign-in attempts. Please wait and try again.");

        // The same error for an unknown email and a wrong password, so the
        // endpoint cannot be used to discover which emails are registered.
        User user = userService.findByEmail(request.email())
                .filter(candidate -> userService.passwordMatches(candidate, request.password()))
                .orElseThrow(() -> ApiException.unauthorized("INVALID_CREDENTIALS", "Incorrect email or password."));

        rateLimiter.reset(key);
        return openSession(user);
    }

    @Transactional
    public Session refresh(String rawRefreshToken) {
        UUID userId = refreshTokenService.consume(rawRefreshToken);
        User user = userService.findById(userId)
                .orElseThrow(() -> ApiException.unauthorized("INVALID_REFRESH_TOKEN",
                        "Your session has expired. Please sign in again."));
        return openSession(user);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    private Session openSession(User user) {
        String accessToken = jwtService.issueAccessToken(user);
        String refreshToken = refreshTokenService.issue(user.getId());
        AuthResponse response = new AuthResponse(
                accessToken, jwtService.accessTokenTtlSeconds(), AuthResponse.UserDto.from(user));
        return new Session(response, refreshToken);
    }
}
