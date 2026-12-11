package com.depottextile.inventory.dto;

import java.util.List;
import java.util.UUID;

public record VariantStockResponse(UUID variantId, int total, List<StockLevelResponse> stores) {

    public VariantStockResponse {
        stores = List.copyOf(stores);
    }
}
