package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ReceptionLineResponse(
        UUID id,
        NamedResponse brand,
        NamedResponse category,
        String invoiceLabel,
        @Schema(description = "Quantity of the invoice; null for a line opened by a scan")
        Integer expectedQuantity,
        @Schema(description = "Null for a caller who is not a manager")
        BigDecimal purchasePrice,
        CartonsResponse cartons,
        List<String> cartonCodes,
        @Schema(description = "Quantity counted by hand at the sorting; null when it was not counted")
        Integer countedQuantity,
        QuantitiesResponse quantities,
        List<ReceptionPartResponse> parts) {

    public ReceptionLineResponse {
        cartonCodes = List.copyOf(cartonCodes);
        parts = List.copyOf(parts);
    }
}
