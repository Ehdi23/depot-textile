package com.depottextile.inventory;

import java.util.UUID;

public interface StockLedger {

    int apply(StockChange change);

    int quantityOf(UUID variantId, UUID storeId);
}
