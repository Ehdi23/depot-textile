package com.depottextile.audit.dto;

import com.depottextile.audit.entity.AuditAction;
import java.time.Instant;
import java.util.UUID;

public record AuditEntryResponse(
        UUID id,
        Instant occurredAt,
        AuditAction action,
        UUID userId,
        String userDisplayName,
        UUID storeId,
        String subjectType,
        UUID subjectId,
        String oldValue,
        String newValue,
        String reason) {
}
