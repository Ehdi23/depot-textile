package com.depottextile.inventory.dto;

import com.depottextile.inventory.StockMovementType;
import java.time.Instant;
import java.util.UUID;

public record StockMovementResponse(
        UUID id,
        UUID variantId,
        UUID storeId,
        StockMovementType type,
        int quantity,
        int quantityAfter,
        UUID userId,
        Instant occurredAt,
        String documentType,
        UUID documentId,
        String reason) {
}
