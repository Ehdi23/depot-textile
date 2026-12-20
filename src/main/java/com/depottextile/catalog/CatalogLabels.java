package com.depottextile.catalog;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface CatalogLabels {

    Map<UUID, String> brandNames(Collection<UUID> brandIds);

    Map<UUID, String> categoryNames(Collection<UUID> categoryIds);

    Map<UUID, ProductLabel> products(Collection<UUID> productIds);
}
