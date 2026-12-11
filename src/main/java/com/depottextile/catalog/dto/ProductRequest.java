package com.depottextile.catalog.dto;

import com.depottextile.shared.Texts;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ProductRequest(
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
