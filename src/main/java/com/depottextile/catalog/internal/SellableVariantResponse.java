package com.depottextile.catalog.internal;

import java.math.BigDecimal;
import java.util.UUID;

record SellableVariantResponse(
        UUID id,
        String sku,
        String barcode,
        String size,
        String colour,
        UUID productId,
        String productReference,
        String productName,
        BigDecimal salePrice,
        boolean active) {
}
