package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

public record ReceptionPartResponse(
        UUID id,
        @Schema(description = "Null for a new article, which the validation creates")
        UUID productId,
        @Schema(description = "Name typed for a new article, or current name of the existing product")
        String productName,
        String size,
        String colour,
        @Schema(description = "Null for an existing product, and for a caller who is not a manager")
        BigDecimal purchasePrice,
        @Schema(description = "Null for an existing product")
        BigDecimal salePrice,
        int quantity) {
}
