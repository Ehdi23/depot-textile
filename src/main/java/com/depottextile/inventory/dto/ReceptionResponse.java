package com.depottextile.inventory.dto;

import com.depottextile.inventory.entity.ReceptionStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReceptionResponse(
        UUID id,
        UUID storeId,
        String label,
        ReceptionStatus status,
        @Schema(description = "True when at least one line comes from the invoice")
        boolean invoiced,
        Instant createdAt,
        Instant validatedAt,
        List<ReceptionLineResponse> lines) {

    public ReceptionResponse {
        lines = List.copyOf(lines);
    }
}
