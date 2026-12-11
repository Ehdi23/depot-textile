package com.depottextile.catalog.internal;

import java.math.BigDecimal;
import java.util.UUID;

record ShelfLabelResponse(
        UUID variantId,
        String qrContent,
        String productReference,
        String productName,
        String sku,
        String barcode,
        String size,
        String colour,
        BigDecimal salePrice) {
}
