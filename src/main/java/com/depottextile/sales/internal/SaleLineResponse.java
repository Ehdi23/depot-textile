package com.depottextile.sales.internal;

import java.math.BigDecimal;
import java.util.UUID;

record SaleLineResponse(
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
