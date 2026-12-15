package com.depottextile.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface VariantCatalog {

    Optional<SellableVariant> findById(UUID variantId);

    Optional<SellableVariant> findByScan(String code);

    Map<UUID, List<UUID>> activeVariantIdsByProduct(Collection<UUID> productIds);
}
