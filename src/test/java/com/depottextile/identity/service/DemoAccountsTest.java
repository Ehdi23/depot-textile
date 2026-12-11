package com.depottextile.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.depottextile.identity.Role;
import com.depottextile.identity.config.DemoProperties;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.repository.AppUserRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

class DemoAccountsTest {

    private static final String PASSWORD = "a-long-enough-value";

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();

    @Test
    void givesThePasswordOnlyToTheAccountsThatWaitForIt() {
        AppUser demo = new AppUser("caissier", "Caissier", DemoAccounts.WAITING_FOR_ITS_PASSWORD, Role.CASHIER);
        when(users.findByPasswordHash(DemoAccounts.WAITING_FOR_ITS_PASSWORD)).thenReturn(List.of(demo));

        accounts(new DemoProperties(PASSWORD, "")).afterSingletonsInstantiated();

        assertThat(encoder.matches(PASSWORD, demo.getPasswordHash())).isTrue();
        assertThat(demo.getPinHash()).isNull();
        verify(users, never()).findAll();
        verify(users).saveAll(List.of(demo));
    }

    @Test
    void givesThePinWhenThereIsOne() {
        AppUser demo = new AppUser("caissier", "Caissier", DemoAccounts.WAITING_FOR_ITS_PASSWORD, Role.CASHIER);
        when(users.findByPasswordHash(DemoAccounts.WAITING_FOR_ITS_PASSWORD)).thenReturn(List.of(demo));

        accounts(new DemoProperties(PASSWORD, "4821")).afterSingletonsInstantiated();

        assertThat(encoder.matches("4821", demo.getPinHash())).isTrue();
    }

    @Test
    void refusesUnusableSecretsBeforeTouchingAnyAccount() {
        assertThatThrownBy(() -> accounts(new DemoProperties("short", "")).afterSingletonsInstantiated())
                .isInstanceOf(IllegalStateException.class);

        verify(users, never()).saveAll(any());
    }

    @Test
    void runsBeforeTheWebServerAcceptsRequestsNotAfter() {
        assertThat(SmartInitializingSingleton.class).isAssignableFrom(DemoAccounts.class);
        assertThat(ApplicationRunner.class.isAssignableFrom(DemoAccounts.class)).isFalse();
        assertThat(CommandLineRunner.class.isAssignableFrom(DemoAccounts.class)).isFalse();
    }

    private DemoAccounts accounts(DemoProperties properties) {
        return new DemoAccounts(users, encoder, properties);
    }
}
