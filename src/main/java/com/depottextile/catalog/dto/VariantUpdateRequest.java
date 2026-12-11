package com.depottextile.catalog.dto;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VariantUpdateRequest(@Size(max = 50) String barcode, @NotNull Boolean active) {

    public VariantUpdateRequest {
        barcode = Texts.trimToNull(barcode);
    }
}
