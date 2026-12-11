package com.depottextile.shared.persistence;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class StoreDatabaseGuardTest {

    private static final String PASSWORD = "spring.datasource.password";

    @Test
    void refusesAPasswordLeftAsAnUnresolvedPlaceholder() {
        MockEnvironment environment = new MockEnvironment().withProperty(PASSWORD, "${DB_PASSWORD}");

        assertThatThrownBy(() -> StoreDatabaseGuard.requireDatabasePassword(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DB_PASSWORD");
    }

    @Test
    void refusesAMissingOrBlankPassword() {
        assertThatThrownBy(() -> StoreDatabaseGuard.requireDatabasePassword(new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> StoreDatabaseGuard.requireDatabasePassword(
                new MockEnvironment().withProperty(PASSWORD, "  ")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void acceptsThePasswordOfTheEnvironment() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(PASSWORD, "${DB_PASSWORD}")
                .withProperty("DB_PASSWORD", "chosen-by-the-shop");

        assertThatCode(() -> StoreDatabaseGuard.requireDatabasePassword(environment)).doesNotThrowAnyException();
    }
}
