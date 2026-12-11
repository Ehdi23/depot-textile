package com.depottextile.sales.dto;

import com.depottextile.sales.entity.PaymentMode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ReceiptResponse(
        String saleNumber,
        Instant completedAt,
        String storeName,
        String storeAddress,
        String storePhone,
        String receiptHeader,
        String receiptFooter,
        String registerCode,
        String cashierName,
        List<ReceiptLineResponse> lines,
        BigDecimal total,
        BigDecimal cashReceived,
        BigDecimal cardAmount,
        BigDecimal changeGiven,
        PaymentMode paymentMode) {

    public ReceiptResponse {
        lines = List.copyOf(lines);
    }
}
