package com.depottextile.sales.internal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

record QuantityRequest(@NotNull @Positive Integer quantity) {
}
