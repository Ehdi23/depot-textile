package com.depottextile.inventory.dto;

import com.depottextile.shared.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(example = "{\"variantId\": \"60000000-0000-0000-0000-000000000001\", "
        + "\"storeId\": \"10000000-0000-0000-0000-000000000001\", \"countedQuantity\": 12, "
        + "\"reason\": \"Inventaire\"}")
public record StockCorrectionRequest(
        @NotNull UUID variantId,
        @NotNull UUID storeId,
        @NotNull @PositiveOrZero Integer countedQuantity,
        @NotBlank @Size(max = 300) String reason) {

    public StockCorrectionRequest {
        reason = Texts.trimToNull(reason);
    }
}
