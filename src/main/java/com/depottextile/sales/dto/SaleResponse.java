package com.depottextile.sales.dto;

import com.depottextile.sales.entity.PaymentMode;
import com.depottextile.sales.entity.SaleStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SaleResponse(
        UUID id,
        String number,
        SaleStatus status,
        UUID registerId,
        UUID storeId,
        UUID cashierId,
        UUID cashSessionId,
        String holdLabel,
        List<SaleLineResponse> lines,
        BigDecimal total,
        BigDecimal cashReceived,
        BigDecimal cardAmount,
        BigDecimal changeGiven,
        PaymentMode paymentMode,
        Instant createdAt,
        Instant completedAt) {

    public SaleResponse {
        lines = List.copyOf(lines);
    }
}
