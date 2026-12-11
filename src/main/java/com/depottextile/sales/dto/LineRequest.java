package com.depottextile.sales.dto;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record LineRequest(@NotBlank @Size(max = 100) String scan, @Positive Integer quantity) {

    public LineRequest {
        scan = Texts.trimToNull(scan);
        if (quantity == null) {
            quantity = 1;
        }
    }
}
