package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record ProductStockResponse(
        UUID productId,
        @Schema(description = "Sum of the stock of the active variants of the product in the store")
        int total,
        @Schema(description = "Smallest stock among the active variants of the product in the store; "
                + "a variant never counted there has 0")
        int lowest) {
}
