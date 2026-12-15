package com.depottextile.inventory;

import java.util.UUID;

public record StockSplitRecorded(
        UUID splitId, UUID variantId, UUID storeId, int quantityBefore, int quantityAfter, UUID userId) {
}
