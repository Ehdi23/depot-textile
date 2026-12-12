package com.depottextile.cash.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "cash_movement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CashMovement {

    private static final int MONEY_SCALE = 2;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    /** Chosen by the caller: the same movement sent twice is recorded once. */
    @Column(name = "request_id", nullable = false, updatable = false, unique = true)
    private UUID requestId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private CashMovementType type;

    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, updatable = false, length = 300)
    private String reason;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    public CashMovement(UUID sessionId, UUID requestId, CashMovementType type, BigDecimal amount, String reason,
            UUID userId, Instant occurredAt) {
        this.sessionId = sessionId;
        this.requestId = requestId;
        this.type = type;
        this.amount = amount.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.reason = reason;
        this.userId = userId;
        this.occurredAt = occurredAt;
    }
}
