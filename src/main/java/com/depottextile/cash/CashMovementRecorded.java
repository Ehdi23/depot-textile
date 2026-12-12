package com.depottextile.cash;

import java.math.BigDecimal;
import java.util.UUID;

public record CashMovementRecorded(
        UUID sessionId, UUID storeId, boolean takenOut, BigDecimal amount, String reason, UUID userId) {
}
