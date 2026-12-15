package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

public record StockSplitResponse(
        UUID id,
        UUID variantId,
        UUID storeId,
        @Schema(description = "Stock left on the split variant in the store once the split was recorded")
        int remaining,
        List<StockSplitPartResponse> parts) {

    public StockSplitResponse {
        parts = List.copyOf(parts);
    }
}
