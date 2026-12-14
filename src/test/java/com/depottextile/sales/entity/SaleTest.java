package com.depottextile.sales.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.depottextile.catalog.SellableVariant;
import com.depottextile.shared.ConflictException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class SaleTest {

    private static final Instant NOW = Instant.parse("2026-01-10T09:00:00Z");
    private static final UUID CASHIER = UUID.randomUUID();
    private static final UUID SESSION = UUID.randomUUID();
    private static final SaleCompletion FIRST = new SaleCompletion("V-00000001", CASHIER, SESSION, NOW);
    private static final SaleCompletion SECOND = new SaleCompletion("V-00000002", CASHIER, SESSION, NOW);

    private final Sale sale = new Sale(UUID.randomUUID(), UUID.randomUUID(), CASHIER, NOW);
    private final SellableVariant shirt = variant("1500.00");

    @Test
    void totalIsTheSumOfQuantityTimesThePriceReadAtTheScan() {
        sale.addLine(shirt, 2);
        sale.addLine(variant("999.50"), 1);
        sale.addLine(shirt, 1);

        assertThat(sale.getLines()).hasSize(2);
        assertThat(sale.quantityOf(shirt.id())).isEqualTo(3);
        assertThat(sale.getTotal()).isEqualByComparingTo("5499.50");
    }

    @Test
    void changeIsWhatExceedsTheTotalAndOnlyCashCanExceedIt() {
        sale.addLine(shirt, 1);

        sale.complete(FIRST, new BigDecimal("1000"), new BigDecimal("700"));

        assertThat(sale.getChangeGiven()).isEqualByComparingTo("200.00");
        assertThat(sale.getPaymentMode()).isEqualTo(PaymentMode.MIXED);
        assertThat(sale.getStatus()).isEqualTo(SaleStatus.COMPLETED);
        assertThat(sale.getCompletedAt()).isEqualTo(NOW);
        assertThat(sale.getCashSessionId()).isEqualTo(SESSION);
    }

    @Test
    void aHeldSaleIsResumedOnItsRegisterAndOnNoOther() {
        sale.addLine(shirt, 1);
        sale.hold("plus tard");

        assertThatThrownBy(() -> sale.resumeOn(UUID.randomUUID()))
                .isInstanceOf(ConflictException.class)
                .hasMessage("sales.sale.held-elsewhere");
        assertThat(sale.getStatus()).isEqualTo(SaleStatus.HELD);
        assertThat(sale.getHoldLabel()).isEqualTo("plus tard");

        sale.resumeOn(sale.getRegisterId());

        assertThat(sale.getStatus()).isEqualTo(SaleStatus.OPEN);
        assertThat(sale.getHoldLabel()).isNull();
        assertThatThrownBy(() -> sale.resumeOn(sale.getRegisterId()))
                .isInstanceOf(ConflictException.class)
                .hasMessage("sales.sale.not-held");
    }

    @Test
    void completedSaleCanNoLongerChange() {
        sale.addLine(shirt, 1);
        sale.complete(FIRST, new BigDecimal("1500"), BigDecimal.ZERO);

        assertThatThrownBy(() -> sale.addLine(shirt, 1)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(sale::abandon).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> sale.hold("plus tard")).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> sale.complete(SECOND, new BigDecimal("1500"), BigDecimal.ZERO))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void saleWithoutPaymentHasNoPaymentMode() {
        assertThat(sale.getPaymentMode()).isNull();
    }

    @Test
    void linesAreNumberedFromOneInTheOrderOfTheScans() {
        sale.addLine(shirt, 1);
        sale.addLine(variant("999.50"), 1);
        sale.addLine(shirt, 1);
        sale.addLine(variant("250.00"), 1);

        assertThat(sale.getLines()).extracting(SaleLine::getLineNo).containsExactly(1, 2, 3);
    }

    @Test
    void quantityOfALineCannotChangeOnceTheSaleIsHeld() {
        sale.addLine(shirt, 1);
        UUID lineId = UUID.randomUUID();
        ReflectionTestUtils.setField(sale.getLines().get(0), "id", lineId);
        sale.hold("plus tard");

        assertThatThrownBy(() -> sale.changeQuantity(lineId, 4))
                .isInstanceOf(ConflictException.class)
                .hasMessage("sales.sale.not-open");
        assertThat(sale.quantityOf(shirt.id())).isEqualTo(1);
        assertThat(sale.getTotal()).isEqualByComparingTo("1500.00");
    }

    private static SellableVariant variant(String price) {
        return new SellableVariant(UUID.randomUUID(), "SKU", null, "M", "Noir", UUID.randomUUID(), "P-000001",
                "T-shirt", new BigDecimal(price), true);
    }
}
