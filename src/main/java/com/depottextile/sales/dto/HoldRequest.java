package com.depottextile.sales.dto;

import com.depottextile.shared.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(example = "{\"label\": \"Cliente robe bleue\"}")
public record HoldRequest(@Size(max = 100) String label) {

    public HoldRequest {
        label = Texts.trimToNull(label);
    }
}
