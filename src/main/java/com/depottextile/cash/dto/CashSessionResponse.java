package com.depottextile.cash.dto;

import com.depottextile.cash.entity.CashSessionStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CashSessionResponse(
        UUID id,
        UUID registerId,
        UUID storeId,
        CashSessionStatus status,
        BigDecimal openingFloat,
        BigDecimal cashSales,
        BigDecimal cardSales,
        int saleCount,
        BigDecimal cashIn,
        BigDecimal cashOut,
        BigDecimal expectedCash,
        BigDecimal countedCash,
        BigDecimal difference,
        UUID openedBy,
        Instant openedAt,
        UUID closedBy,
        Instant closedAt) {
}
