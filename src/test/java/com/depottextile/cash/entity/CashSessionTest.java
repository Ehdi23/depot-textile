package com.depottextile.cash.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.depottextile.shared.ConflictException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CashSessionTest {

    private static final Instant OPENING = Instant.parse("2026-01-10T08:00:00Z");
    private static final Instant CLOSING = Instant.parse("2026-01-10T19:00:00Z");
    private static final UUID CASHIER = UUID.randomUUID();
    private static final UUID REGISTER = UUID.randomUUID();
    private static final UUID STORE = UUID.randomUUID();

    private final CashSession session = new CashSession(REGISTER, STORE, new BigDecimal("5000"), CASHIER, OPENING);

    @Test
    void aNewSessionIsOpenAndHoldsOnlyItsFloat() {
        assertThat(session.getStatus()).isEqualTo(CashSessionStatus.OPEN);
        assertThat(session.getRegisterId()).isEqualTo(REGISTER);
        assertThat(session.getStoreId()).isEqualTo(STORE);
        assertThat(session.getOpenedBy()).isEqualTo(CASHIER);
        assertThat(session.getOpenedAt()).isEqualTo(OPENING);
        assertThat(session.getOpeningFloat()).isEqualTo(new BigDecimal("5000.00"));
        assertThat(session.getExpectedCash()).isEqualTo(new BigDecimal("5000.00"));
        assertThat(session.getSaleCount()).isZero();
        assertThat(session.getCountedCash()).isNull();
        assertThat(session.getDifference()).isNull();
    }

    @Test
    void expectedCashIsFloatPlusCashSalesPlusCashInMinusCashOut() {
        session.recordSale(new BigDecimal("1500"), BigDecimal.ZERO);
        session.recordSale(new BigDecimal("500"), new BigDecimal("1000"));
        session.recordMovement(CashMovementType.CASH_IN, new BigDecimal("200.50"));
        session.recordMovement(CashMovementType.CASH_OUT, new BigDecimal("800"));

        assertThat(session.getCashSales()).isEqualTo(new BigDecimal("2000.00"));
        assertThat(session.getCardSales()).isEqualTo(new BigDecimal("1000.00"));
        assertThat(session.getSaleCount()).isEqualTo(2);
        assertThat(session.getCashIn()).isEqualTo(new BigDecimal("200.50"));
        assertThat(session.getCashOut()).isEqualTo(new BigDecimal("800.00"));
        assertThat(session.getExpectedCash()).isEqualTo(new BigDecimal("6400.50"));
    }

    @Test
    void cardSalesNeverEnterTheDrawer() {
        session.recordSale(BigDecimal.ZERO, new BigDecimal("2500"));

        assertThat(session.getExpectedCash()).isEqualTo(new BigDecimal("5000.00"));
    }

    @Test
    void takingOutAllTheDrawerHoldsIsAllowedButNotOneCentimeMore() {
        assertThatThrownBy(() -> session.recordMovement(CashMovementType.CASH_OUT, new BigDecimal("5000.01")))
                .isInstanceOf(ConflictException.class)
                .hasMessage("cash.movement.exceeds-drawer")
                .satisfies(refusal -> assertThat(((ConflictException) refusal).getArguments())
                        .containsExactly("5000.00"));
        assertThat(session.getCashOut()).isEqualTo(new BigDecimal("0.00"));

        session.recordMovement(CashMovementType.CASH_OUT, new BigDecimal("5000.00"));

        assertThat(session.getExpectedCash()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void cashPutInIsNeverLimitedByWhatTheDrawerHolds() {
        session.recordMovement(CashMovementType.CASH_IN, new BigDecimal("90000"));

        assertThat(session.getCashIn()).isEqualTo(new BigDecimal("90000.00"));
        assertThat(session.getCashOut()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void totalsStopAtTheLargestAmountTheDatabaseCanHold() {
        BigDecimal largest = new BigDecimal("9999999999.99");
        session.recordSale(largest, largest);
        session.recordMovement(CashMovementType.CASH_IN, largest);

        assertThatThrownBy(() -> session.recordSale(new BigDecimal("0.01"), BigDecimal.ZERO))
                .isInstanceOf(ConflictException.class).hasMessage("cash.total.too-large");
        assertThatThrownBy(() -> session.recordSale(BigDecimal.ZERO, new BigDecimal("0.01")))
                .isInstanceOf(ConflictException.class).hasMessage("cash.total.too-large");
        assertThatThrownBy(() -> session.recordMovement(CashMovementType.CASH_IN, new BigDecimal("0.01")))
                .isInstanceOf(ConflictException.class).hasMessage("cash.total.too-large")
                .satisfies(refusal -> assertThat(((ConflictException) refusal).getArguments())
                        .containsExactly("9999999999.99"));
        assertThat(session.getCashSales()).isEqualTo(largest);
        assertThat(session.getCardSales()).isEqualTo(largest);
        assertThat(session.getCashIn()).isEqualTo(largest);
        assertThat(session.getSaleCount()).isEqualTo(1);
    }

    @Test
    void closingKeepsTheCountedCashAndItsDifferenceWithTheExpectedCash() {
        session.recordSale(new BigDecimal("1500"), BigDecimal.ZERO);

        session.close(new BigDecimal("6400"), CASHIER, CLOSING);

        assertThat(session.getStatus()).isEqualTo(CashSessionStatus.CLOSED);
        assertThat(session.getCountedCash()).isEqualTo(new BigDecimal("6400.00"));
        assertThat(session.getDifference()).isEqualTo(new BigDecimal("-100.00"));
        assertThat(session.getClosedBy()).isEqualTo(CASHIER);
        assertThat(session.getClosedAt()).isEqualTo(CLOSING);
    }

    @Test
    void aClosedSessionCanNoLongerChange() {
        session.close(new BigDecimal("5000"), CASHIER, CLOSING);

        assertThatThrownBy(() -> session.recordSale(BigDecimal.ONE, BigDecimal.ZERO))
                .isInstanceOf(ConflictException.class).hasMessage("cash.session.closed");
        assertThatThrownBy(() -> session.recordMovement(CashMovementType.CASH_IN, BigDecimal.ONE))
                .isInstanceOf(ConflictException.class).hasMessage("cash.session.closed");
        assertThatThrownBy(() -> session.recordMovement(CashMovementType.CASH_OUT, BigDecimal.ONE))
                .isInstanceOf(ConflictException.class).hasMessage("cash.session.closed");
        assertThatThrownBy(() -> session.close(BigDecimal.TEN, CASHIER, CLOSING.plusSeconds(60)))
                .isInstanceOf(ConflictException.class).hasMessage("cash.session.closed");
        assertThat(session.getSaleCount()).isZero();
        assertThat(session.getExpectedCash()).isEqualTo(new BigDecimal("5000.00"));
        assertThat(session.getCountedCash()).isEqualTo(new BigDecimal("5000.00"));
        assertThat(session.getDifference()).isEqualTo(new BigDecimal("0.00"));
        assertThat(session.getClosedAt()).isEqualTo(CLOSING);
    }
}
