package com.depottextile.cash.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.depottextile.cash.dto.OpenSessionRequest;
import com.depottextile.cash.mapper.CashMapper;
import com.depottextile.cash.repository.CashMovementRepository;
import com.depottextile.cash.repository.CashSessionRepository;
import com.depottextile.identity.CurrentUser;
import com.depottextile.shared.ConflictException;
import com.depottextile.store.RegisterInfo;
import com.depottextile.store.StoreDirectory;
import com.depottextile.store.StoreInfo;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class CashSessionServiceTest {

    private static final UUID REGISTER = UUID.randomUUID();

    @Mock
    private CashSessionRepository sessions;

    @Mock
    private CashMovementRepository movements;

    @Mock
    private CashMapper mapper;

    @Mock
    private StoreDirectory stores;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private ApplicationEventPublisher events;

    private CashSessionService service;

    @BeforeEach
    void createService() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-10T08:00:00Z"), ZoneOffset.UTC);
        service = new CashSessionService(sessions, movements, mapper, stores, currentUser, events, clock);
    }

    @Test
    void aSaleThatArrivesJustAfterTheClosingIsRefusedAndNotCounted() {
        when(sessions.lockOpenOf(REGISTER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recordSale(REGISTER, BigDecimal.TEN, BigDecimal.ZERO))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("messageKey", "cash.session.none-open");
    }

    @Test
    void openingThatLosesTheRaceOnTheUniqueKeyIsAConflict() {
        aRegisterWithoutOpenSession();
        when(sessions.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uq_open_register"));

        assertThatThrownBy(() -> service.open(new OpenSessionRequest(REGISTER, BigDecimal.TEN)))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("messageKey", "cash.session.already-open");
    }

    @Test
    void openingThatWaitsTooLongForTheOtherCallIsAConflict() {
        aRegisterWithoutOpenSession();
        when(sessions.saveAndFlush(any())).thenThrow(new CannotAcquireLockException("lock timeout"));

        assertThatThrownBy(() -> service.open(new OpenSessionRequest(REGISTER, BigDecimal.TEN)))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("messageKey", "cash.session.already-open");
    }

    private void aRegisterWithoutOpenSession() {
        StoreInfo store = new StoreInfo(UUID.randomUUID(), "ALG1", "Boutique", null, null, null, null, true);
        when(stores.findRegister(REGISTER))
                .thenReturn(Optional.of(new RegisterInfo(REGISTER, "C1", "Caisse 1", true, store)));
        when(sessions.existsByOpenRegisterId(REGISTER)).thenReturn(false);
        when(currentUser.id()).thenReturn(UUID.randomUUID());
    }
}
