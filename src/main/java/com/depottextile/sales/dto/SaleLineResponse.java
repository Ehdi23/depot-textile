package com.depottextile.sales.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record SaleLineResponse(
        UUID id,
        UUID variantId,
        String sku,
        String productName,
        String size,
        String colour,
        BigDecimal unitPrice,
        int quantity,
        BigDecimal lineTotal,
        boolean insufficientStock) {
}
