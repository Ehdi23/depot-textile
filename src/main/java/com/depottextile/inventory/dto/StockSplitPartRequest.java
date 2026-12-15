package com.depottextile.inventory.dto;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StockSplitPartRequest(
        @Size(max = 30) String size,
        @Size(max = 50) String colour,
        @NotNull @Min(1) @Max(1_000_000) Integer quantity) {

    public StockSplitPartRequest {
        size = Texts.trimToNull(size);
        colour = Texts.trimToNull(colour);
    }
}
