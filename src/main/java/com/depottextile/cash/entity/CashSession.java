package com.depottextile.cash.entity;

import com.depottextile.shared.ConflictException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "cash_session")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CashSession {

    private static final int MONEY_SCALE = 2;
    private static final BigDecimal LARGEST_STORABLE = new BigDecimal("9999999999.99");

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Version
    private long version;

    @Column(name = "register_id", nullable = false, updatable = false)
    private UUID registerId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    /** Unique and emptied at closing: the database itself refuses two open sessions on a register. */
    @Getter(AccessLevel.NONE)
    @Column(name = "open_register_id", unique = true)
    private UUID openRegisterId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CashSessionStatus status = CashSessionStatus.OPEN;

    @Column(name = "opening_float", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal openingFloat;

    @Column(name = "cash_sales", nullable = false, precision = 12, scale = 2)
    private BigDecimal cashSales = money(BigDecimal.ZERO);

    @Column(name = "card_sales", nullable = false, precision = 12, scale = 2)
    private BigDecimal cardSales = money(BigDecimal.ZERO);

    @Column(name = "sale_count", nullable = false)
    private int saleCount;

    @Column(name = "cash_in", nullable = false, precision = 12, scale = 2)
    private BigDecimal cashIn = money(BigDecimal.ZERO);

    @Column(name = "cash_out", nullable = false, precision = 12, scale = 2)
    private BigDecimal cashOut = money(BigDecimal.ZERO);

    @Column(name = "counted_cash", precision = 12, scale = 2)
    private BigDecimal countedCash;

    @Column(name = "cash_difference", precision = 12, scale = 2)
    private BigDecimal difference;

    @Column(name = "opened_by", nullable = false, updatable = false)
    private UUID openedBy;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    @Column(name = "closed_by")
    private UUID closedBy;

    @Column(name = "closed_at")
    private Instant closedAt;

    public CashSession(UUID registerId, UUID storeId, BigDecimal openingFloat, UUID openedBy, Instant openedAt) {
        this.registerId = registerId;
        this.storeId = storeId;
        this.openRegisterId = registerId;
        this.openingFloat = money(openingFloat);
        this.openedBy = openedBy;
        this.openedAt = openedAt;
    }

    public BigDecimal getExpectedCash() {
        return openingFloat.add(cashSales).add(cashIn).subtract(cashOut);
    }

    public void recordSale(BigDecimal cashAmount, BigDecimal cardAmount) {
        requireOpen();
        BigDecimal cashAfter = sum(cashSales, cashAmount);
        cardSales = sum(cardSales, cardAmount);
        cashSales = cashAfter;
        saleCount++;
    }

    public void recordMovement(CashMovementType type, BigDecimal amount) {
        requireOpen();
        if (type == CashMovementType.CASH_IN) {
            cashIn = sum(cashIn, amount);
            return;
        }
        if (amount.compareTo(getExpectedCash()) > 0) {
            throw new ConflictException("cash.movement.exceeds-drawer", getExpectedCash().toPlainString());
        }
        cashOut = sum(cashOut, amount);
    }

    public void close(BigDecimal counted, UUID userId, Instant now) {
        requireOpen();
        countedCash = money(counted);
        difference = countedCash.subtract(getExpectedCash());
        closedBy = userId;
        closedAt = now;
        status = CashSessionStatus.CLOSED;
        openRegisterId = null;
    }

    private void requireOpen() {
        if (status != CashSessionStatus.OPEN) {
            throw new ConflictException("cash.session.closed");
        }
    }

    private static BigDecimal sum(BigDecimal total, BigDecimal amount) {
        BigDecimal result = money(total.add(amount));
        if (result.compareTo(LARGEST_STORABLE) > 0) {
            throw new ConflictException("cash.total.too-large", LARGEST_STORABLE.toPlainString());
        }
        return result;
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
