package com.depottextile.inventory;

import java.util.UUID;

/** The quantity is signed: negative when stock leaves the store. */
public record StockChange(
        UUID variantId,
        UUID storeId,
        int quantity,
        StockMovementType type,
        UUID userId,
        String documentType,
        UUID documentId,
        String reason) {
}
