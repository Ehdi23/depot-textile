package com.depottextile.inventory.repository;

import com.depottextile.inventory.entity.StockLevel;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockLevelRepository extends JpaRepository<StockLevel, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from StockLevel l where l.variantId = :variantId and l.storeId = :storeId")
    Optional<StockLevel> lock(@Param("variantId") UUID variantId, @Param("storeId") UUID storeId);

    Optional<StockLevel> findByVariantIdAndStoreId(UUID variantId, UUID storeId);

    List<StockLevel> findByVariantId(UUID variantId);

    Page<StockLevel> findByStoreId(UUID storeId, Pageable pageable);

    List<StockLevel> findByStoreIdAndVariantIdIn(UUID storeId, Collection<UUID> variantIds);
}
