package com.depottextile.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.depottextile.catalog.ProductVariants;
import com.depottextile.catalog.SellableVariant;
import com.depottextile.identity.CurrentUser;
import com.depottextile.inventory.StockChange;
import com.depottextile.inventory.StockLedger;
import com.depottextile.inventory.entity.Reception;
import com.depottextile.inventory.entity.ReceptionLine;
import com.depottextile.inventory.entity.ReceptionPart;
import com.depottextile.inventory.repository.ReceptionRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

/** Two validations that receive the same variants must lock their stock levels in the same order. */
@ExtendWith(MockitoExtension.class)
class ReceptionValidationServiceTest {

    private static final Instant NOW = Instant.parse("2026-03-12T09:00:00Z");
    private static final UUID LOW = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID MIDDLE = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID HIGH = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Mock
    private ReceptionRepository receptions;

    @Mock
    private ReceptionCatalog catalog;

    @Mock
    private ProductVariants variants;

    @Mock
    private StockLedger ledger;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private ApplicationEventPublisher events;

    @Test
    void stockLevelsAreChangedInTheOrderOfTheVariantIdentifiers() {
        UUID id = UUID.randomUUID();
        UUID product = UUID.randomUUID();
        Reception reception = new Reception(UUID.randomUUID(), UUID.randomUUID(), "Arrivage", UUID.randomUUID(), NOW);
        ReceptionLine line = new ReceptionLine(reception, UUID.randomUUID(), null);
        reception.add(line);
        line.sort(null, 6);
        line.add(new ReceptionPart(line, null, "L", null, 1).named("Polo", null, new BigDecimal("2000.00")));
        line.add(new ReceptionPart(line, null, "S", null, 2).named("Polo", null, new BigDecimal("2000.00")));
        line.add(new ReceptionPart(line, null, "M", null, 3).named("Polo", null, new BigDecimal("2000.00")));
        when(receptions.lock(id)).thenReturn(Optional.of(reception));
        when(variants.newProduct(any())).thenReturn(product);
        when(variants.variantWith(product, "L", null)).thenReturn(variant(HIGH));
        when(variants.variantWith(product, "S", null)).thenReturn(variant(LOW));
        when(variants.variantWith(product, "M", null)).thenReturn(variant(MIDDLE));
        ReceptionValidationService service = new ReceptionValidationService(receptions, catalog, variants, ledger,
                currentUser, events, Clock.fixed(NOW, ZoneOffset.UTC));

        service.validate(id);

        ArgumentCaptor<StockChange> changes = ArgumentCaptor.forClass(StockChange.class);
        verify(ledger, times(3)).apply(changes.capture());
        assertThat(changes.getAllValues()).extracting(StockChange::variantId).containsExactly(LOW, MIDDLE, HIGH);
        assertThat(changes.getAllValues()).extracting(StockChange::quantity).containsExactly(2, 3, 1);
    }

    private static SellableVariant variant(UUID id) {
        return new SellableVariant(id, "SKU", null, null, null, null, null, null, null, true);
    }
}
