package com.depottextile.sales.internal;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

record LineRequest(@NotBlank @Size(max = 100) String scan, @Positive Integer quantity) {

    LineRequest {
        scan = Texts.trimToNull(scan);
        if (quantity == null) {
            quantity = 1;
        }
    }
}
