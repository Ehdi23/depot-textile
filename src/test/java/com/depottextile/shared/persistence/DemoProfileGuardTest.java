package com.depottextile.shared.persistence;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class DemoProfileGuardTest {

    @Test
    void refusesToLoadDemonstrationDataInAShop() {
        MockEnvironment shop = new MockEnvironment();
        shop.setActiveProfiles("demo", "store");

        assertThatThrownBy(() -> DemoProfileGuard.refuseDemoInAShop(shop))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("store");
    }

    @Test
    void acceptsDemonstrationDataOnADevelopmentMachine() {
        MockEnvironment development = new MockEnvironment();
        development.setActiveProfiles("local", "demo");

        assertThatCode(() -> DemoProfileGuard.refuseDemoInAShop(development)).doesNotThrowAnyException();
    }
}
