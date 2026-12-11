package com.depottextile.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.depottextile.identity.Role;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AppUserTest {

    private static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");

    private final AppUser user = new AppUser("karim", "Karim", "hash", Role.CASHIER);

    @Test
    void staysOpenUnderFiveFailures() {
        for (int attempt = 0; attempt < 4; attempt++) {
            user.registerFailedLogin(NOW);
        }

        assertThat(user.isLockedAt(NOW)).isFalse();
    }

    @Test
    void locksForFiveMinutesAtTheFifthFailure() {
        for (int attempt = 0; attempt < 5; attempt++) {
            user.registerFailedLogin(NOW);
        }

        assertThat(user.isLockedAt(NOW.plus(Duration.ofMinutes(4)))).isTrue();
        assertThat(user.isLockedAt(NOW.plus(Duration.ofMinutes(5)))).isFalse();
    }

    @Test
    void successfulLoginForgetsEarlierFailures() {
        for (int attempt = 0; attempt < 4; attempt++) {
            user.registerFailedLogin(NOW);
        }
        user.registerSuccessfulLogin();
        user.registerFailedLogin(NOW);

        assertThat(user.isLockedAt(NOW)).isFalse();
    }
}
