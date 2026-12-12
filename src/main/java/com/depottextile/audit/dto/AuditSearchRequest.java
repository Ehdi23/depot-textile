package com.depottextile.audit.dto;

import com.depottextile.audit.entity.AuditAction;
import java.time.Instant;
import java.util.UUID;

public record AuditSearchRequest(
        AuditAction action, UUID userId, UUID subjectId, UUID storeId, Instant from, Instant to) {
}
