package com.depottextile.cash.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(example = "{\"registerId\": \"20000000-0000-0000-0000-000000000001\", \"openingFloat\": 5000.00}")
public record OpenSessionRequest(
        @NotNull UUID registerId,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal openingFloat) {
}
