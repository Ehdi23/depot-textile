package com.depottextile.cash.dto;

import com.depottextile.cash.entity.CashMovementType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CashMovementResponse(
        UUID id,
        UUID sessionId,
        UUID requestId,
        CashMovementType type,
        BigDecimal amount,
        String reason,
        UUID userId,
        Instant occurredAt) {
}
