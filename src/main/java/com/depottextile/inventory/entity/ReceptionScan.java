package com.depottextile.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "reception_scan")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReceptionScan {

    @Id
    @Column(name = "request_id", updatable = false)
    private UUID requestId;

    @Column(name = "reception_id", nullable = false, updatable = false)
    private UUID receptionId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    public ReceptionScan(UUID requestId, UUID receptionId, Instant occurredAt) {
        this.requestId = requestId;
        this.receptionId = receptionId;
        this.occurredAt = occurredAt;
    }
}
