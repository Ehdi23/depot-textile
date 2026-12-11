package com.depottextile.catalog.repository;

import com.depottextile.catalog.entity.ProductVariant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, UUID> {

    @EntityGraph(attributePaths = "product")
    Optional<ProductVariant> findByBarcode(String barcode);

    @EntityGraph(attributePaths = "product")
    Optional<ProductVariant> findBySku(String sku);

    @EntityGraph(attributePaths = "product")
    Optional<ProductVariant> findWithProductById(UUID id);

    Optional<ProductVariant> findByIdAndProductId(UUID id, UUID productId);

    boolean existsBySku(String sku);

    boolean existsByBarcode(String barcode);
}
