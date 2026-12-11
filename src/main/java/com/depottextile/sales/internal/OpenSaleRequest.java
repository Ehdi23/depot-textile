package com.depottextile.sales.internal;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

record OpenSaleRequest(@NotNull UUID registerId) {
}
