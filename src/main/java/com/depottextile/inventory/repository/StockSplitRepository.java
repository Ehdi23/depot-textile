package com.depottextile.inventory.repository;

import com.depottextile.inventory.entity.StockSplit;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockSplitRepository extends JpaRepository<StockSplit, UUID> {

    @EntityGraph(attributePaths = "parts")
    Optional<StockSplit> findByRequestId(UUID requestId);
}
