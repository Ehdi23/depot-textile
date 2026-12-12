package com.depottextile.cash.repository;

import com.depottextile.cash.entity.CashMovement;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CashMovementRepository extends JpaRepository<CashMovement, UUID> {

    Optional<CashMovement> findByRequestId(UUID requestId);

    Page<CashMovement> findBySessionId(UUID sessionId, Pageable pageable);
}
