package com.depottextile.catalog.repository;

import java.util.UUID;

public interface ActiveVariantLink {

    UUID getProductId();

    UUID getVariantId();
}
