package com.depottextile.audit.mapper;

import com.depottextile.audit.dto.AuditEntryResponse;
import com.depottextile.audit.entity.AuditEntry;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface AuditMapper {

    AuditEntryResponse toResponse(AuditEntry entry, String userDisplayName);
}
