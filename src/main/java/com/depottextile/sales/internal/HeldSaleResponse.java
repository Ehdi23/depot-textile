package com.depottextile.sales.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

record HeldSaleResponse(
        UUID id, String holdLabel, UUID registerId, UUID cashierId, BigDecimal total, Instant createdAt) {
}
