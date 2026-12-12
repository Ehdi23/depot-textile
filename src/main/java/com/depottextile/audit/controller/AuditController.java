package com.depottextile.audit.controller;

import com.depottextile.audit.dto.AuditEntryResponse;
import com.depottextile.audit.dto.AuditSearchRequest;
import com.depottextile.audit.service.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit-entries")
@RequiredArgsConstructor
@Tag(name = "Audit journal", description = "Sensitive actions with their author and date; read only")
public class AuditController {

    private final AuditService service;

    @GetMapping
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Journal of sensitive actions, newest first, by page",
            description = "Optionally for one action, one author (userId), one subject such as the account a "
                    + "login was tried on (subjectId), one store, or a period (from included, to excluded). "
                    + "A line is never modified or deleted.")
    public PagedModel<AuditEntryResponse> search(
            @ParameterObject AuditSearchRequest request,
            @ParameterObject @PageableDefault(sort = "occurredAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return new PagedModel<>(service.search(request, pageable));
    }
}
