package com.depottextile.sales.repository;

import com.depottextile.sales.entity.SaleScan;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleScanRepository extends JpaRepository<SaleScan, UUID> {
}
