package com.depottextile.cash;

import java.math.BigDecimal;
import java.util.UUID;

public record CashSessionClosed(
        UUID sessionId, UUID storeId, BigDecimal expectedCash, BigDecimal countedCash, UUID userId) {
}
