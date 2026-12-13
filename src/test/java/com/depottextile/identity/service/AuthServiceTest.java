package com.depottextile.identity.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.depottextile.identity.CurrentUser;
import com.depottextile.identity.dto.SetupRequest;
import com.depottextile.identity.mapper.UserMapper;
import com.depottextile.identity.repository.AppUserRepository;
import com.depottextile.identity.repository.InstallationRepository;
import com.depottextile.shared.ConflictException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AppUserRepository users;

    @Mock
    private InstallationRepository installations;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private TokenIssuer tokens;

    @Mock
    private UserMapper mapper;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private ApplicationEventPublisher events;

    private AuthService service;

    @BeforeEach
    void createService() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-10T09:00:00Z"), ZoneOffset.UTC);
        service = new AuthService(users, installations, passwordEncoder, tokens, mapper, currentUser, events, clock);
    }

    @Test
    void setupThatLosesTheRaceOnTheKeyIsAConflictAndCreatesNoUser() {
        when(installations.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("pk_installation"));

        assertThatThrownBy(() -> service.setUp(request()))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("messageKey", "identity.setup.already-done");
        verify(users, never()).save(any());
    }

    @Test
    void setupThatWaitsTooLongForTheOtherCallIsAConflictAndCreatesNoUser() {
        when(installations.saveAndFlush(any())).thenThrow(new CannotAcquireLockException("lock timeout"));

        assertThatThrownBy(() -> service.setUp(request()))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("messageKey", "identity.setup.already-done");
        verify(users, never()).save(any());
    }

    private static SetupRequest request() {
        return new SetupRequest("admin", "Admin", UUID.randomUUID().toString());
    }
}
