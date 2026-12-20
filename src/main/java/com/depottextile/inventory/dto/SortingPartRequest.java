package com.depottextile.inventory.dto;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record SortingPartRequest(
        UUID productId,
        @Size(max = 200) String productName,
        @Size(max = 30) String size,
        @Size(max = 50) String colour,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal purchasePrice,
        @Positive @Digits(integer = 10, fraction = 2) BigDecimal salePrice,
        @NotNull @Min(1) @Max(1_000_000) Integer quantity) {

    public SortingPartRequest {
        productName = Texts.trimToNull(productName);
        size = Texts.trimToNull(size);
        colour = Texts.trimToNull(colour);
    }
}
