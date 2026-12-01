package com.codelens.auth.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.codelens.auth.AuthenticatedUser;
import com.codelens.common.config.CodeLensProperties;
import com.codelens.user.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-unit-test";
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void issuedTokenRoundTripsToTheSameUser() {
        JwtService service = service(SECRET, Clock.fixed(NOW, ZoneOffset.UTC));
        User user = new User("dev@example.com", "dev", "hash");

        Optional<AuthenticatedUser> parsed = service.parse(service.issueAccessToken(user));

        assertThat(parsed).contains(new AuthenticatedUser(user.getId(), "dev@example.com", "dev"));
    }

    @Test
    void expiredTokenIsRejected() {
        String token = service(SECRET, Clock.fixed(NOW, ZoneOffset.UTC))
                .issueAccessToken(new User("dev@example.com", "dev", "hash"));

        JwtService later = service(SECRET, Clock.fixed(NOW.plus(Duration.ofMinutes(16)), ZoneOffset.UTC));

        assertThat(later.parse(token)).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String token = service("another-secret-another-secret-another-secret", Clock.fixed(NOW, ZoneOffset.UTC))
                .issueAccessToken(new User("dev@example.com", "dev", "hash"));

        assertThat(service(SECRET, Clock.fixed(NOW, ZoneOffset.UTC)).parse(token)).isEmpty();
    }

    @Test
    void tamperedAndMalformedTokensAreRejected() {
        JwtService service = service(SECRET, Clock.fixed(NOW, ZoneOffset.UTC));
        String token = service.issueAccessToken(new User("dev@example.com", "dev", "hash"));

        assertThat(service.parse(token.substring(0, token.length() - 3) + "abc")).isEmpty();
        assertThat(service.parse("garbage")).isEmpty();
        assertThat(service.parse("")).isEmpty();
    }

    @Test
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> service("too-short", Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    private static JwtService service(String secret, Clock clock) {
        var jwt = new CodeLensProperties.Jwt(secret, Duration.ofMinutes(15), Duration.ofDays(7));
        var security = new CodeLensProperties.Security(jwt, null, null, null);
        return new JwtService(new CodeLensProperties(security, null, null, null, null), clock);
    }
}
