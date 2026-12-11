package com.depottextile.catalog.internal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ProductVariantRepository extends JpaRepository<ProductVariant, UUID> {

    Optional<ProductVariant> findByBarcode(String barcode);

    Optional<ProductVariant> findBySku(String sku);
}
