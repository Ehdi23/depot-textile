package com.depottextile.inventory;

import java.util.UUID;

public record StockCorrected(
        UUID variantId, UUID storeId, int quantityBefore, int quantityAfter, UUID userId, String reason) {
}
