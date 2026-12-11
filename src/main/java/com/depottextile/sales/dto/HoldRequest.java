package com.depottextile.sales.dto;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.Size;

public record HoldRequest(@Size(max = 100) String label) {

    public HoldRequest {
        label = Texts.trimToNull(label);
    }
}
