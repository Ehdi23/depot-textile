package com.depottextile.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.depottextile.identity.CurrentUser;
import com.depottextile.inventory.dto.ReceptionRequest;
import com.depottextile.inventory.dto.ReceptionResponse;
import com.depottextile.inventory.entity.Reception;
import com.depottextile.inventory.mapper.ReceptionMapper;
import com.depottextile.inventory.repository.ReceptionRepository;
import com.depottextile.shared.ConflictException;
import com.depottextile.store.StoreDirectory;
import com.depottextile.store.StoreInfo;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Two creations with one request id at the same instant: the loser of the insert answers like a repeat. */
@ExtendWith(MockitoExtension.class)
class ReceptionServiceTest {

    private static final Instant NOW = Instant.parse("2026-03-12T09:00:00Z");

    @Mock
    private ReceptionRepository receptions;

    @Mock
    private ReceptionCatalog catalog;

    @Mock
    private ReceptionMapper mapper;

    @Mock
    private StoreDirectory stores;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private ApplicationEventPublisher events;

    @Mock
    private PlatformTransactionManager transactionManager;

    private ReceptionService service;
    private ReceptionRequest request;
    private DataIntegrityViolationException insertedByTheOtherCall;

    @BeforeEach
    void theInsertLosesAgainstAnotherCall() {
        service = new ReceptionService(receptions, catalog, mapper, stores, currentUser, events,
                new TransactionTemplate(transactionManager), Clock.fixed(NOW, ZoneOffset.UTC));
        request = new ReceptionRequest(UUID.randomUUID(), UUID.randomUUID(), "Arrivage");
        insertedByTheOtherCall = new DataIntegrityViolationException("uq_reception_request");
        when(stores.findStore(request.storeId())).thenReturn(Optional.of(mock(StoreInfo.class)));
        when(currentUser.id()).thenReturn(UUID.randomUUID());
        when(receptions.saveAndFlush(any())).thenThrow(insertedByTheOtherCall);
    }

    @Test
    void aCreationThatLosesTheInsertAnswersWithTheReceptionOfTheOtherCall() {
        Reception winner = new Reception(request.requestId(), request.storeId(), "Arrivage", UUID.randomUUID(), NOW);
        ReceptionResponse answer = mock(ReceptionResponse.class);
        when(receptions.findByRequestId(request.requestId())).thenReturn(Optional.empty(), Optional.of(winner));
        when(catalog.view(winner)).thenReturn(answer);

        assertThat(service.create(request)).isSameAs(answer);
        verify(events, never()).publishEvent(any());
    }

    @Test
    void aCreationThatLosesTheInsertToAnotherReceptionIsRefused() {
        Reception other = new Reception(request.requestId(), request.storeId(), "Autre", UUID.randomUUID(), NOW);
        when(receptions.findByRequestId(request.requestId())).thenReturn(Optional.empty(), Optional.of(other));

        assertThatThrownBy(() -> service.create(request)).isInstanceOf(ConflictException.class)
                .hasMessage("inventory.reception.request-reused");
    }

    @Test
    void anInsertRefusedForAnotherReasonIsNotHidden() {
        when(receptions.findByRequestId(request.requestId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request)).isSameAs(insertedByTheOtherCall);
    }
}
