package com.depottextile.catalog.dto;

import com.depottextile.shared.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(example = "{\"size\": \"M\", \"colour\": \"Rouge\", \"barcode\": \"6130000009042\", \"active\": true}")
public record VariantUpdateRequest(
        @Size(max = 30) String size,
        @Size(max = 50) String colour,
        @Size(max = 50) String barcode,
        @NotNull Boolean active) {

    public VariantUpdateRequest {
        size = Texts.trimToNull(size);
        colour = Texts.trimToNull(colour);
        barcode = Texts.trimToNull(barcode);
    }
}
