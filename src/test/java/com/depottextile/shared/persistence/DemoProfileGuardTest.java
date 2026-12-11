package com.depottextile.shared.persistence;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

class DemoProfileGuardTest {

    private static final String URL = "spring.datasource.url";
    private static final String IN_MEMORY = "jdbc:h2:mem:depottextile-demo;MODE=PostgreSQL";

    @Test
    void refusesToLoadDemonstrationDataInAShop() {
        MockEnvironment shop = new MockEnvironment().withProperty(URL, IN_MEMORY);
        shop.setActiveProfiles("demo", "store");

        assertThatThrownBy(() -> DemoProfileGuard.refuseDemoInAShop(shop))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("store");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "jdbc:h2:file:/shop/db/depot-textile;MODE=PostgreSQL",
        "jdbc:h2:/shop/db/depot-textile",
        "jdbc:postgresql://localhost/depot",
        ""})
    void refusesToLoadDemonstrationDataInADatabaseThatIsKept(String url) {
        MockEnvironment development = new MockEnvironment().withProperty(URL, url);
        development.setActiveProfiles("local", "demo");

        assertThatThrownBy(() -> DemoProfileGuard.refuseDemoInAShop(development))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("memory");
    }

    @Test
    void refusesWhenNoDatabaseIsNamed() {
        MockEnvironment development = new MockEnvironment();
        development.setActiveProfiles("local", "demo");

        assertThatThrownBy(() -> DemoProfileGuard.refuseDemoInAShop(development))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void acceptsDemonstrationDataInMemoryOnADevelopmentMachine() {
        MockEnvironment development = new MockEnvironment().withProperty(URL, IN_MEMORY);
        development.setActiveProfiles("local", "demo");

        assertThatCode(() -> DemoProfileGuard.refuseDemoInAShop(development)).doesNotThrowAnyException();
    }
}
