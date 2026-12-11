package com.depottextile.inventory.dto;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record StockCorrectionRequest(
        @NotNull UUID variantId,
        @NotNull UUID storeId,
        @NotNull @PositiveOrZero Integer countedQuantity,
        @NotBlank @Size(max = 300) String reason) {

    public StockCorrectionRequest {
        reason = Texts.trimToNull(reason);
    }
}
