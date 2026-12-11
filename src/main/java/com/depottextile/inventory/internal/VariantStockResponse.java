package com.depottextile.inventory.internal;

import java.util.List;
import java.util.UUID;

record VariantStockResponse(UUID variantId, int total, List<StockLevelResponse> stores) {

    VariantStockResponse {
        stores = List.copyOf(stores);
    }
}
