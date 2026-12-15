package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record StockSplitPartResponse(
        UUID variantId,
        String size,
        String colour,
        int quantity,
        @Schema(description = "Stock of this variant in the store once the split was recorded")
        int quantityAfter) {
}
