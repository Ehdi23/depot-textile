package com.depottextile.inventory.repository;

import com.depottextile.inventory.entity.Reception;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReceptionRepository extends JpaRepository<Reception, UUID>, JpaSpecificationExecutor<Reception> {

    Optional<Reception> findByRequestId(UUID requestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reception r where r.id = :id")
    Optional<Reception> lock(@Param("id") UUID id);

    @Query("""
            select l.reception.id as receptionId, count(l) as lineCount,
                   sum(coalesce(l.expectedQuantity, l.cartonCount * l.piecesPerCarton)) as announcedQuantity
            from ReceptionLine l
            where l.reception.id in :receptionIds
            group by l.reception.id
            """)
    List<ReceptionTotals> totalsOf(@Param("receptionIds") Collection<UUID> receptionIds);
}
