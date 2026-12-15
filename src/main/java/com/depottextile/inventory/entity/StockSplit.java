package com.depottextile.inventory.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "stock_split")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockSplit {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "request_id", nullable = false, updatable = false, unique = true)
    private UUID requestId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false)
    private int remaining;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @OneToMany(mappedBy = "split", cascade = CascadeType.ALL)
    @OrderBy("lineNo")
    private final List<StockSplitPart> parts = new ArrayList<>();

    public StockSplit(UUID requestId, UUID variantId, UUID storeId, UUID userId, Instant occurredAt) {
        this.requestId = requestId;
        this.variantId = variantId;
        this.storeId = storeId;
        this.userId = userId;
        this.occurredAt = occurredAt;
    }

    public void leaves(int remainingInTheLot) {
        this.remaining = remainingInTheLot;
    }

    public void addPart(StockSplitPart part) {
        parts.add(part);
    }

    public boolean isOf(UUID otherVariantId, UUID otherStoreId) {
        return variantId.equals(otherVariantId) && storeId.equals(otherStoreId);
    }

    public List<StockSplitPart> getParts() {
        return List.copyOf(parts);
    }
}
