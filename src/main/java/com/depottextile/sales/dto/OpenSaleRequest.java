package com.depottextile.sales.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record OpenSaleRequest(@NotNull UUID registerId) {
}
