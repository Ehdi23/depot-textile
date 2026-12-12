package com.depottextile.cash.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

@Schema(example = "{\"countedCash\": 18500.00}")
public record CloseSessionRequest(
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal countedCash) {
}
