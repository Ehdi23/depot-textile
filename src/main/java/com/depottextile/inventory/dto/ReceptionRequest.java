package com.depottextile.inventory.dto;

import com.depottextile.shared.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(example = "{\"requestId\": \"7b0e6a52-5c5e-4a57-9d0c-3f1f1c2a9e13\", "
        + "\"storeId\": \"10000000-0000-0000-0000-000000000001\", \"label\": \"Arrivage du 12 mars\"}")
public record ReceptionRequest(
        @NotNull UUID requestId,
        @NotNull UUID storeId,
        @NotBlank @Size(max = 100) String label) {

    public ReceptionRequest {
        label = Texts.trimToNull(label);
    }
}
