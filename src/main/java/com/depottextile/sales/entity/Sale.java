package com.depottextile.sales.entity;

import com.depottextile.catalog.SellableVariant;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.NotFoundException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "sale")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Sale {

    private static final int MONEY_SCALE = 2;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Version
    private long version;

    @Column(name = "sale_number", unique = true, length = 20)
    private String number;

    @Column(name = "register_id", nullable = false, updatable = false)
    private UUID registerId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "cashier_id", nullable = false)
    private UUID cashierId;

    @Column(name = "cash_session_id")
    private UUID cashSessionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SaleStatus status = SaleStatus.OPEN;

    @Column(name = "hold_label", length = 100)
    private String holdLabel;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total = zero();

    @Column(name = "cash_received", precision = 12, scale = 2)
    private BigDecimal cashReceived;

    @Column(name = "card_amount", precision = 12, scale = 2)
    private BigDecimal cardAmount;

    @Column(name = "change_given", precision = 12, scale = 2)
    private BigDecimal changeGiven;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo")
    private final List<SaleLine> lines = new ArrayList<>();

    public Sale(UUID registerId, UUID storeId, UUID cashierId, Instant createdAt) {
        this.registerId = registerId;
        this.storeId = storeId;
        this.cashierId = cashierId;
        this.createdAt = createdAt;
    }

    public List<SaleLine> getLines() {
        return List.copyOf(lines);
    }

    public int quantityOf(UUID variantId) {
        return lineOfVariant(variantId).map(SaleLine::getQuantity).orElse(0);
    }

    public void addLine(SellableVariant variant, int quantity) {
        requireOpen();
        Optional<SaleLine> existing = lineOfVariant(variant.id());
        if (existing.isPresent()) {
            existing.get().setQuantity(existing.get().getQuantity() + quantity);
        } else {
            int next = lines.stream().mapToInt(SaleLine::getLineNo).max().orElse(0) + 1;
            lines.add(new SaleLine(this, next, variant, quantity));
        }
        computeTotal();
    }

    public SaleLine line(UUID lineId) {
        return lines.stream().filter(line -> lineId.equals(line.getId())).findFirst()
                .orElseThrow(() -> new NotFoundException("sales.line.not-found"));
    }

    public void changeQuantity(UUID lineId, int quantity) {
        requireOpen();
        line(lineId).setQuantity(quantity);
        computeTotal();
    }

    public void removeLine(UUID lineId) {
        requireOpen();
        lines.remove(line(lineId));
        computeTotal();
    }

    public void hold(String label) {
        requireOpen();
        requireLines();
        status = SaleStatus.HELD;
        holdLabel = label;
    }

    public void resumeOn(UUID onRegisterId) {
        if (status != SaleStatus.HELD) {
            throw new ConflictException("sales.sale.not-held");
        }
        if (!registerId.equals(onRegisterId)) {
            throw new ConflictException("sales.sale.held-elsewhere");
        }
        status = SaleStatus.OPEN;
        holdLabel = null;
    }

    public void abandon() {
        if (status != SaleStatus.OPEN && status != SaleStatus.HELD) {
            throw new ConflictException("sales.sale.not-open");
        }
        status = SaleStatus.ABANDONED;
    }

    public void requireOpen() {
        if (status != SaleStatus.OPEN) {
            throw new ConflictException("sales.sale.not-open");
        }
    }

    public void requirePayableWith(BigDecimal cash, BigDecimal card) {
        requireOpen();
        requireLines();
        if (card.compareTo(total) > 0) {
            throw new ConflictException("sales.payment.card-exceeds-total");
        }
        BigDecimal missing = total.subtract(cash).subtract(card);
        if (missing.signum() > 0) {
            throw new ConflictException("sales.payment.insufficient", money(missing).toPlainString());
        }
    }

    public void complete(SaleCompletion completion, BigDecimal cash, BigDecimal card) {
        requirePayableWith(cash, card);
        number = completion.number();
        cashierId = completion.cashierId();
        cashSessionId = completion.cashSessionId();
        cashReceived = money(cash);
        cardAmount = money(card);
        changeGiven = money(cash.add(card).subtract(total));
        status = SaleStatus.COMPLETED;
        completedAt = completion.completedAt();
    }

    public PaymentMode getPaymentMode() {
        if (cardAmount == null) {
            return null;
        }
        if (cardAmount.signum() == 0) {
            return PaymentMode.CASH;
        }
        return cardAmount.compareTo(total) == 0 ? PaymentMode.CARD : PaymentMode.MIXED;
    }

    private Optional<SaleLine> lineOfVariant(UUID variantId) {
        return lines.stream().filter(line -> line.getVariantId().equals(variantId)).findFirst();
    }

    private void requireLines() {
        if (lines.isEmpty()) {
            throw new ConflictException("sales.sale.empty");
        }
    }

    private void computeTotal() {
        total = money(lines.stream().map(SaleLine::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static BigDecimal zero() {
        return money(BigDecimal.ZERO);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
