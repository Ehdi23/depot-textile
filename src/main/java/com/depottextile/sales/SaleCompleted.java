package com.depottextile.sales;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** The cash amount is what stays in the drawer: the cash received minus the change given. */
public record SaleCompleted(
        UUID saleId,
        String number,
        UUID storeId,
        UUID registerId,
        UUID cashierId,
        BigDecimal total,
        BigDecimal cashAmount,
        BigDecimal cardAmount,
        Instant completedAt) {
}
