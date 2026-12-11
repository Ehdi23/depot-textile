package com.depottextile.inventory.internal;

import java.util.UUID;

record StockLevelResponse(UUID variantId, UUID storeId, int quantity) {
}
