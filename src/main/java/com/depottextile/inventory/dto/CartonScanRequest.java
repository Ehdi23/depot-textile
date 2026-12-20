package com.depottextile.inventory.dto;

import com.depottextile.shared.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(example = "{\"requestId\": \"7b0e6a52-5c5e-4a57-9d0c-3f1f1c2a9e14\", \"code\": \"900001\", "
        + "\"brandId\": \"30000000-0000-0000-0000-000000000001\", \"piecesPerCarton\": 12}")
public record CartonScanRequest(
        @NotNull UUID requestId,
        @NotBlank @Size(max = 100) String code,
        @NotNull UUID brandId,
        UUID categoryId,
        @NotNull @Min(1) @Max(1000) Integer piecesPerCarton) {

    public CartonScanRequest {
        code = Texts.trimToNull(code);
    }
}
