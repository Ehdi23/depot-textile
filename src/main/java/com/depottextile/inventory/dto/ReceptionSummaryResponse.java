package com.depottextile.inventory.dto;

import com.depottextile.inventory.entity.ReceptionStatus;
import java.time.Instant;
import java.util.UUID;

public record ReceptionSummaryResponse(
        UUID id,
        String label,
        ReceptionStatus status,
        Instant createdAt,
        long lineCount,
        long announcedQuantity) {
}
