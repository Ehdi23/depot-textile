package com.depottextile.catalog.repository;

import com.depottextile.catalog.entity.ProductVariant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, UUID> {

    @EntityGraph(attributePaths = "product")
    Optional<ProductVariant> findByBarcode(String barcode);

    @EntityGraph(attributePaths = "product")
    Optional<ProductVariant> findBySku(String sku);

    @EntityGraph(attributePaths = "product")
    Optional<ProductVariant> findWithProductById(UUID id);

    Optional<ProductVariant> findByIdAndProductId(UUID id, UUID productId);

    @Query("""
            select v.product.id as productId, count(v) as variants
            from ProductVariant v
            where v.product.id in :productIds
            group by v.product.id
            """)
    List<VariantCount> countByProduct(@Param("productIds") Collection<UUID> productIds);

    boolean existsBySku(String sku);

    boolean existsByBarcode(String barcode);
}
