package com.depottextile.sales.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Schema(example = "{\"quantity\": 1}")
public record QuantityRequest(@NotNull @Positive Integer quantity) {
}
