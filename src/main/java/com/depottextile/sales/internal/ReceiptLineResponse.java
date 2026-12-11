package com.depottextile.sales.internal;

import java.math.BigDecimal;

record ReceiptLineResponse(
        String productName,
        String sku,
        String size,
        String colour,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal) {
}
