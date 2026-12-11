package com.depottextile.catalog;

import java.math.BigDecimal;
import java.util.UUID;

public record ProductPriceChanged(
        UUID productId,
        BigDecimal oldPurchasePrice,
        BigDecimal newPurchasePrice,
        BigDecimal oldSalePrice,
        BigDecimal newSalePrice) {
}
