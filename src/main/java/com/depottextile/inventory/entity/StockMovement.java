package com.depottextile.inventory.entity;

import com.depottextile.inventory.StockChange;
import com.depottextile.inventory.StockMovementType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "stock_movement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private StockMovementType type;

    @Column(nullable = false, updatable = false)
    private int quantity;

    @Column(name = "quantity_after", nullable = false, updatable = false)
    private int quantityAfter;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "document_type", updatable = false, length = 30)
    private String documentType;

    @Column(name = "document_id", updatable = false)
    private UUID documentId;

    @Column(updatable = false, length = 300)
    private String reason;

    public StockMovement(StockChange change, int quantityAfter, Instant occurredAt) {
        this.variantId = change.variantId();
        this.storeId = change.storeId();
        this.type = change.type();
        this.quantity = change.quantity();
        this.quantityAfter = quantityAfter;
        this.userId = change.userId();
        this.occurredAt = occurredAt;
        this.documentType = change.documentType();
        this.documentId = change.documentId();
        this.reason = change.reason();
    }
}
