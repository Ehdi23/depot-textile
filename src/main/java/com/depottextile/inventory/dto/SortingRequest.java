package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

@Schema(example = "{\"countedQuantity\": 22, \"parts\": [{\"productName\": \"Polo\", \"size\": \"M\", "
        + "\"colour\": \"Bleu\", \"purchasePrice\": 850.00, \"salePrice\": 2000.00, \"quantity\": 10}, "
        + "{\"productId\": \"50000000-0000-0000-0000-000000000001\", \"size\": \"XL\", \"colour\": \"Noir\", "
        + "\"quantity\": 6}]}")
public record SortingRequest(
        UUID categoryId,
        @Min(0) @Max(1_000_000) Integer countedQuantity,
        @NotNull @Size(max = 100) List<@Valid @NotNull SortingPartRequest> parts) {

    public SortingRequest {
        parts = parts == null ? null : List.copyOf(parts);
    }
}
