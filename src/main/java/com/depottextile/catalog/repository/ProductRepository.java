package com.depottextile.catalog.repository;

import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.entity.Product;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product> {

    Optional<Product> findByReference(String reference);

    @Override
    @EntityGraph(attributePaths = {"category", "brand"})
    Page<Product> findAll(Specification<Product> filter, Pageable pageable);

    @Query("""
            select p.id as productId, v.id as variantId
            from Product p left join p.variants v on v.active = true
            where p.id in :productIds
            """)
    List<ActiveVariantLink> findActiveVariantLinks(@Param("productIds") Collection<UUID> productIds);

    @EntityGraph(attributePaths = {"category", "brand", "variants"})
    Optional<Product> findWithVariantsById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> lock(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"category", "brand", "variants"})
    Optional<Product> findWithVariantsByRequestId(UUID requestId);

    boolean existsByReference(String reference);

    boolean existsByCategory(Category category);

    boolean existsByBrand(Brand brand);

    @Query(value = "select nextval('product_reference_seq')", nativeQuery = true)
    long nextReferenceNumber();
}
