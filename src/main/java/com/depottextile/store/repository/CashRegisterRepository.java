package com.depottextile.store.repository;

import com.depottextile.store.entity.CashRegister;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CashRegisterRepository extends JpaRepository<CashRegister, UUID> {

    Page<CashRegister> findByStoreId(UUID storeId, Pageable pageable);

    Optional<CashRegister> findByIdAndStoreId(UUID id, UUID storeId);

    @EntityGraph(attributePaths = "store")
    Optional<CashRegister> findWithStoreById(UUID id);

    boolean existsByStoreIdAndCode(UUID storeId, String code);
}
