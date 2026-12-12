package com.depottextile.sales.entity;

import java.time.Instant;
import java.util.UUID;

public record SaleCompletion(String number, UUID cashierId, UUID cashSessionId, Instant completedAt) {
}
