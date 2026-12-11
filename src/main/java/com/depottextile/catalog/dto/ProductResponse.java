package com.depottextile.catalog.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ProductResponse(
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

    public ProductResponse {
        variants = List.copyOf(variants);
    }
}
