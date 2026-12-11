package com.depottextile.catalog.dto;

import com.depottextile.shared.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(example = "{\"size\": \"XL\", \"colour\": \"Noir\", \"barcode\": \"6130000009035\"}")
public record VariantRequest(
        @Size(max = 60) String sku,
        @Size(max = 30) String size,
        @Size(max = 50) String colour,
        @Size(max = 50) String barcode) {

    public static final VariantRequest WITHOUT_SIZE_OR_COLOUR = new VariantRequest(null, null, null, null);

    public VariantRequest {
        sku = Texts.trimToNull(sku);
        size = Texts.trimToNull(size);
        colour = Texts.trimToNull(colour);
        barcode = Texts.trimToNull(barcode);
    }
}
