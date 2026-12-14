package com.depottextile.sales.repository;

import com.depottextile.sales.entity.Sale;
import com.depottextile.sales.entity.SaleStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleRepository extends JpaRepository<Sale, UUID> {

    @EntityGraph(attributePaths = "lines")
    Optional<Sale> findWithLinesById(UUID id);

    @Query("""
            select s from Sale s
            where s.registerId = :registerId and s.cashierId = :cashierId
              and s.status = com.depottextile.sales.entity.SaleStatus.OPEN and s.lines is empty
            order by s.createdAt
            """)
    List<Sale> findEmptyOpenSales(@Param("registerId") UUID registerId, @Param("cashierId") UUID cashierId);

    Page<Sale> findByStoreIdAndStatus(UUID storeId, SaleStatus status, Pageable pageable);

    @Query("""
            select s from Sale s
            where s.storeId = :storeId and s.registerId = :registerId
              and s.status = com.depottextile.sales.entity.SaleStatus.HELD
            """)
    Page<Sale> findHeldOnRegister(
            @Param("storeId") UUID storeId, @Param("registerId") UUID registerId, Pageable pageable);

    boolean existsByRegisterIdAndStatus(UUID registerId, SaleStatus status);

    @Query(value = "select nextval('sale_number_seq')", nativeQuery = true)
    long nextNumber();
}
