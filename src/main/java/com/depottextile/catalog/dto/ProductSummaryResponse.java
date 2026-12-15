package com.depottextile.catalog.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ProductSummaryResponse(
        UUID id,
        String reference,
        String name,
        String categoryName,
        String brandName,
        BigDecimal salePrice,
        int alertThreshold,
        int variantCount,
        boolean active) {
}
