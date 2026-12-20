package com.depottextile.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.depottextile.audit.entity.AuditEntry;
import com.depottextile.audit.repository.AuditEntryRepository;
import com.depottextile.identity.AccountChange;
import com.depottextile.identity.AccountChanged;
import com.depottextile.identity.CurrentUser;
import com.depottextile.inventory.ReceptionCancelled;
import com.depottextile.inventory.ReceptionCreated;
import com.depottextile.inventory.ReceptionInvoiceReplaced;
import com.depottextile.inventory.ReceptionValidated;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuditJournalTest {

    private static final Instant NOW = Instant.parse("2026-01-10T09:00:00Z");

    @Mock
    private AuditEntryRepository entries;

    @Mock
    private CurrentUser currentUser;

    @ParameterizedTest
    @EnumSource(AccountChange.class)
    void everyAccountChangeHasItsLineUnderTheSameName(AccountChange change) {
        UUID account = UUID.randomUUID();
        UUID author = UUID.randomUUID();
        AuditJournal journal = new AuditJournal(entries, currentUser, Clock.fixed(NOW, ZoneOffset.UTC));

        journal.on(new AccountChanged(account, change, "avant", "après", author));

        ArgumentCaptor<AuditEntry> saved = ArgumentCaptor.forClass(AuditEntry.class);
        verify(entries).save(saved.capture());
        assertThat(saved.getValue().getAction().name()).isEqualTo(change.name());
        assertThat(saved.getValue().getSubjectId()).isEqualTo(account);
        assertThat(saved.getValue().getUserId()).isEqualTo(author);
        assertThat(saved.getValue().getOldValue()).isEqualTo("avant");
        assertThat(saved.getValue().getNewValue()).isEqualTo("après");
        assertThat(saved.getValue().getOccurredAt()).isEqualTo(NOW);
    }

    @Test
    void aLineKeepsTheInstantTheDatabaseCanStoreSoThatReadingItBackGivesTheSameOne() {
        Instant precise = Instant.parse("2026-01-10T09:00:00.123456789Z");
        AuditJournal journal = new AuditJournal(entries, currentUser, Clock.fixed(precise, ZoneOffset.UTC));

        journal.on(AccountChanged.of(UUID.randomUUID(), AccountChange.PIN_CHANGED, UUID.randomUUID()));

        ArgumentCaptor<AuditEntry> saved = ArgumentCaptor.forClass(AuditEntry.class);
        verify(entries).save(saved.capture());
        assertThat(saved.getValue().getOccurredAt()).isEqualTo(Instant.parse("2026-01-10T09:00:00.123456Z"));
    }

    @Test
    void everyStepOfAReceptionHasItsLineOnTheReception() {
        UUID reception = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID author = UUID.randomUUID();
        AuditJournal journal = new AuditJournal(entries, currentUser, Clock.fixed(NOW, ZoneOffset.UTC));

        journal.on(new ReceptionCreated(reception, store, author, "Arrivage"));
        journal.on(new ReceptionInvoiceReplaced(reception, store, author, 2, 5));
        journal.on(new ReceptionValidated(reception, store, author, 48));
        journal.on(new ReceptionCancelled(reception, store, author));

        ArgumentCaptor<AuditEntry> saved = ArgumentCaptor.forClass(AuditEntry.class);
        verify(entries, times(4)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(entry -> entry.getAction().name()).containsExactly(
                "RECEPTION_CREATED", "RECEPTION_INVOICE_REPLACED", "RECEPTION_VALIDATED", "RECEPTION_CANCELLED");
        assertThat(saved.getAllValues()).extracting(AuditEntry::getOldValue).containsExactly(null, "2", null, null);
        assertThat(saved.getAllValues()).extracting(AuditEntry::getNewValue)
                .containsExactly("Arrivage", "5", "48", null);
        assertThat(saved.getAllValues()).allSatisfy(entry -> {
            assertThat(entry.getSubjectType()).isEqualTo("RECEPTION");
            assertThat(entry.getSubjectId()).isEqualTo(reception);
            assertThat(entry.getStoreId()).isEqualTo(store);
            assertThat(entry.getUserId()).isEqualTo(author);
            assertThat(entry.getOccurredAt()).isEqualTo(NOW);
        });
    }
}
