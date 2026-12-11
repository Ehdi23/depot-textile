package com.depottextile.shared.persistence;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

class StartupProfileGuardTest {

    @Test
    void refusesAStartWithoutAProfile() {
        assertThatThrownBy(() -> StartupProfileGuard.requireKnownProfile(new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("store")
                .hasMessageContaining("local");
    }

    @Test
    void refusesAProfileItDoesNotKnow() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("Store");

        assertThatThrownBy(() -> StartupProfileGuard.requireKnownProfile(environment))
                .isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"store", "local"})
    void acceptsTheProfileOfAShopAndTheOneOfDevelopment(String profile) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);

        assertThatCode(() -> StartupProfileGuard.requireKnownProfile(environment)).doesNotThrowAnyException();
    }
}
