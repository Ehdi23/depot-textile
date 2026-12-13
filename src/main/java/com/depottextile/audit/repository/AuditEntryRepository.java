package com.depottextile.audit.repository;

import com.depottextile.audit.entity.AuditEntry;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.Repository;

/** Extends the bare Repository on purpose: a journal line can be added and read, nothing else. */
public interface AuditEntryRepository extends Repository<AuditEntry, UUID> {

    AuditEntry save(AuditEntry entry);

    Page<AuditEntry> findAll(Specification<AuditEntry> filter, Pageable pageable);
}
