package com.depottextile.inventory.dto;

import java.util.UUID;

public record StockLevelResponse(UUID variantId, UUID storeId, int quantity) {
}
