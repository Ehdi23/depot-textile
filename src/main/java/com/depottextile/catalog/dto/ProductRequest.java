package com.depottextile.catalog.dto;

import com.depottextile.shared.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Schema(example = "{\"requestId\": \"7b0e6a52-5c5e-4a57-9d0c-3f1f1c2a9e13\", "
        + "\"name\": \"T-shirt coton\", \"description\": \"Col rond, manches courtes\", "
        + "\"purchasePrice\": 800.00, \"salePrice\": 1500.00, \"alertThreshold\": 3, "
        + "\"variants\": [{\"size\": \"M\", \"colour\": \"Noir\", \"barcode\": \"6130000009011\"}, "
        + "{\"size\": \"L\", \"colour\": \"Noir\", \"barcode\": \"6130000009028\"}]}")
public record ProductRequest(
        @NotNull UUID requestId,
        @Size(max = 50) String reference,
        @NotBlank @Size(max = 200) String name,
        @Size(max = 2000) String description,
        UUID categoryId,
        UUID brandId,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal purchasePrice,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal salePrice,
        @NotNull @PositiveOrZero Integer alertThreshold,
        List<@Valid @NotNull VariantRequest> variants) {

    public ProductRequest {
        reference = Texts.trimToNull(reference);
        name = Texts.trimToNull(name);
        description = Texts.trimToNull(description);
        variants = variants == null || variants.isEmpty()
                ? List.of(VariantRequest.WITHOUT_SIZE_OR_COLOUR)
                : List.copyOf(variants);
    }
}
