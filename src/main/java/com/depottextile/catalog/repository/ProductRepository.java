package com.depottextile.catalog.repository;

import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.entity.Product;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductRepository extends JpaRepository<Product, UUID> {

    Optional<Product> findByReference(String reference);

    @Override
    @EntityGraph(attributePaths = {"category", "brand"})
    Page<Product> findAll(Pageable pageable);

    @EntityGraph(attributePaths = {"category", "brand", "variants"})
    Optional<Product> findWithVariantsById(UUID id);

    boolean existsByReference(String reference);

    boolean existsByCategory(Category category);

    boolean existsByBrand(Brand brand);

    @Query(value = "select nextval('product_reference_seq')", nativeQuery = true)
    long nextReferenceNumber();
}
