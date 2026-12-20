package com.depottextile.inventory.dto;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record InvoiceLineRequest(
        @NotBlank @Size(max = 200) String label,
        @NotNull UUID brandId,
        UUID categoryId,
        @NotNull @Min(1) @Max(1_000_000) Integer quantity,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal purchasePrice) {

    public InvoiceLineRequest {
        label = Texts.trimToNull(label);
    }
}
