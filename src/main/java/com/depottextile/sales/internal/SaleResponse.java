package com.depottextile.sales.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record SaleResponse(
        UUID id,
        String number,
        SaleStatus status,
        UUID registerId,
        UUID storeId,
        UUID cashierId,
        String holdLabel,
        List<SaleLineResponse> lines,
        BigDecimal total,
        BigDecimal cashReceived,
        BigDecimal cardAmount,
        BigDecimal changeGiven,
        PaymentMode paymentMode,
        Instant createdAt,
        Instant completedAt) {

    SaleResponse {
        lines = List.copyOf(lines);
    }
}
