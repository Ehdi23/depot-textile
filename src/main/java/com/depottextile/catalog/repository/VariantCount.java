package com.depottextile.catalog.repository;

import java.util.UUID;

public interface VariantCount {

    UUID getProductId();

    long getVariants();
}
