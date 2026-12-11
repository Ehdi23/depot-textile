package com.depottextile.sales.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record HeldSaleResponse(
        UUID id, String holdLabel, UUID registerId, UUID cashierId, BigDecimal total, Instant createdAt) {
}
