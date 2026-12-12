package com.depottextile.cash.repository;

import com.depottextile.cash.entity.CashSession;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CashSessionRepository extends JpaRepository<CashSession, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CashSession s where s.id = :id")
    Optional<CashSession> lock(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CashSession s where s.openRegisterId = :registerId")
    Optional<CashSession> lockOpenOf(@Param("registerId") UUID registerId);

    Optional<CashSession> findByOpenRegisterId(UUID registerId);

    /** A check before a lock must not load the session: the locked read would then meet a stale copy. */
    boolean existsByOpenRegisterId(UUID registerId);

    Page<CashSession> findByRegisterId(UUID registerId, Pageable pageable);
}
