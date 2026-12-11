package com.depottextile.catalog;

import java.util.Optional;
import java.util.UUID;

public interface VariantCatalog {

    Optional<SellableVariant> findById(UUID variantId);

    Optional<SellableVariant> findByScan(String code);
}
