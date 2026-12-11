package com.depottextile.sales.dto;

import java.math.BigDecimal;

public record ReceiptLineResponse(
        String productName,
        String sku,
        String size,
        String colour,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal) {
}
