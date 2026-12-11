package com.depottextile.catalog.internal;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

record VariantUpdateRequest(@Size(max = 50) String barcode, @NotNull Boolean active) {

    VariantUpdateRequest {
        barcode = Texts.trimToNull(barcode);
    }
}
