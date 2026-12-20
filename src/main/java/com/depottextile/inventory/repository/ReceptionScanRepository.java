package com.depottextile.inventory.repository;

import com.depottextile.inventory.entity.ReceptionScan;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReceptionScanRepository extends JpaRepository<ReceptionScan, UUID> {
}
