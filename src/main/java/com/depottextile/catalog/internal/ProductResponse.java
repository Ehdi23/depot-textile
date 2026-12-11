package com.depottextile.catalog.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record ProductResponse(
        UUID id,
        String reference,
        String name,
        String description,
        CategoryResponse category,
        BrandResponse brand,
        BigDecimal purchasePrice,
        BigDecimal salePrice,
        int alertThreshold,
        boolean active,
        List<VariantResponse> variants,
        Instant createdAt,
        Instant updatedAt) {

    ProductResponse {
        variants = List.copyOf(variants);
    }
}
