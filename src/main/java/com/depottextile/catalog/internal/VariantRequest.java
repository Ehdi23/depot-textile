package com.depottextile.catalog.internal;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.Size;

record VariantRequest(
        @Size(max = 60) String sku,
        @Size(max = 30) String size,
        @Size(max = 50) String colour,
        @Size(max = 50) String barcode) {

    static final VariantRequest WITHOUT_SIZE_OR_COLOUR = new VariantRequest(null, null, null, null);

    VariantRequest {
        sku = Texts.trimToNull(sku);
        size = Texts.trimToNull(size);
        colour = Texts.trimToNull(colour);
        barcode = Texts.trimToNull(barcode);
    }
}
