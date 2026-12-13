package com.depottextile.cash;

import java.math.BigDecimal;
import java.util.UUID;

public record CashSessionOpened(UUID sessionId, UUID storeId, BigDecimal openingFloat, UUID userId) {
}
