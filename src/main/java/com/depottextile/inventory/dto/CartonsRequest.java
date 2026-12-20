package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(example = "{\"count\": 3, \"piecesPerCarton\": 12}")
public record CartonsRequest(
        @NotNull @Min(0) @Max(1000) Integer count,
        @NotNull @Min(1) @Max(1000) Integer piecesPerCarton) {
}
