package com.depottextile.catalog.dto;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record ProductUpdateRequest(
        @NotBlank @Size(max = 200) String name,
        @Size(max = 2000) String description,
        UUID categoryId,
        UUID brandId,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal purchasePrice,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal salePrice,
        @NotNull @PositiveOrZero Integer alertThreshold,
        @NotNull Boolean active) {

    public ProductUpdateRequest {
        name = Texts.trimToNull(name);
        description = Texts.trimToNull(description);
    }
}
