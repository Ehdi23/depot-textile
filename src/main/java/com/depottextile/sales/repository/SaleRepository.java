package com.depottextile.sales.repository;

import com.depottextile.sales.entity.Sale;
import com.depottextile.sales.entity.SaleStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SaleRepository extends JpaRepository<Sale, UUID> {

    @EntityGraph(attributePaths = "lines")
    Optional<Sale> findWithLinesById(UUID id);

    Page<Sale> findByStoreIdAndStatus(UUID storeId, SaleStatus status, Pageable pageable);

    @Query(value = "select nextval('sale_number_seq')", nativeQuery = true)
    long nextNumber();
}
