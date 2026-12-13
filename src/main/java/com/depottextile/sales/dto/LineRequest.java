package com.depottextile.sales.dto;

import com.depottextile.shared.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(example = "{\"requestId\": \"7b0e6a52-5c5e-4a57-9d0c-3f1f1c2a9e12\", \"scan\": \"6130000000017\", "
        + "\"quantity\": 1}")
public record LineRequest(
        @NotNull UUID requestId, @NotBlank @Size(max = 100) String scan, @Positive Integer quantity) {

    public LineRequest {
        scan = Texts.trimToNull(scan);
        if (quantity == null) {
            quantity = 1;
        }
    }
}
