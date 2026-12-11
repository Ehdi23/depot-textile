package com.depottextile.sales.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Schema(example = "{\"registerId\": \"20000000-0000-0000-0000-000000000001\"}")
public record OpenSaleRequest(@NotNull UUID registerId) {
}
