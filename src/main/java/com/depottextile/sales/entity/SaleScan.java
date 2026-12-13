package com.depottextile.sales.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One row per scan that was added to a sale: the same scan sent again finds it and adds nothing. */
@Entity
@Table(name = "sale_scan")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SaleScan {

    @Id
    @Column(name = "request_id", updatable = false)
    private UUID requestId;

    @Column(name = "sale_id", nullable = false, updatable = false)
    private UUID saleId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    public SaleScan(UUID requestId, UUID saleId, Instant occurredAt) {
        this.requestId = requestId;
        this.saleId = saleId;
        this.occurredAt = occurredAt;
    }
}
