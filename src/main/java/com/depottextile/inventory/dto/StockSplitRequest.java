package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

@Schema(example = "{\"requestId\": \"7b0e6a52-5c5e-4a57-9d0c-3f1f1c2a9e12\", "
        + "\"storeId\": \"10000000-0000-0000-0000-000000000001\", "
        + "\"variantId\": \"60000000-0000-0000-0000-000000000001\", "
        + "\"parts\": [{\"size\": \"M\", \"colour\": \"Rouge\", \"quantity\": 12}, "
        + "{\"colour\": \"Bleu\", \"quantity\": 10}]}")
public record StockSplitRequest(
        @NotNull UUID requestId,
        @NotNull UUID storeId,
        @NotNull UUID variantId,
        @NotEmpty @Size(max = 100) List<@Valid @NotNull StockSplitPartRequest> parts) {

    public StockSplitRequest {
        parts = parts == null ? List.of() : List.copyOf(parts);
    }
}
