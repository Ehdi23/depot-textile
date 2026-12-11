package com.depottextile.catalog.internal;

import java.math.BigDecimal;
import java.util.UUID;

record ProductSummaryResponse(
        UUID id,
        String reference,
        String name,
        String categoryName,
        String brandName,
        BigDecimal salePrice,
        boolean active) {
}
