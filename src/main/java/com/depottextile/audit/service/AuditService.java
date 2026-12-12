package com.depottextile.audit.service;

import com.depottextile.audit.dto.AuditEntryResponse;
import com.depottextile.audit.dto.AuditSearchRequest;
import com.depottextile.audit.entity.AuditEntry;
import com.depottextile.audit.mapper.AuditMapper;
import com.depottextile.audit.repository.AuditEntryRepository;
import com.depottextile.identity.UserDirectory;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuditService {

    private static final String OCCURRED_AT = "occurredAt";

    private final AuditEntryRepository entries;
    private final AuditMapper mapper;
    private final UserDirectory users;

    public Page<AuditEntryResponse> search(AuditSearchRequest request, Pageable pageable) {
        Specification<AuditEntry> filter = (root, query, builder) ->
                builder.and(conditions(request, root, builder).toArray(Predicate[]::new));
        Map<UUID, String> names = new HashMap<>();
        return entries.findAll(filter, pageable)
                .map(entry -> mapper.toResponse(entry, nameOf(entry.getUserId(), names)));
    }

    private static List<Predicate> conditions(AuditSearchRequest request, Root<AuditEntry> root,
            CriteriaBuilder builder) {
        List<Predicate> conditions = new ArrayList<>();
        exactValues(request).forEach((field, value) -> conditions.add(builder.equal(root.get(field), value)));
        if (request.from() != null) {
            conditions.add(builder.greaterThanOrEqualTo(root.get(OCCURRED_AT), request.from()));
        }
        if (request.to() != null) {
            conditions.add(builder.lessThan(root.get(OCCURRED_AT), request.to()));
        }
        return conditions;
    }

    private static Map<String, Object> exactValues(AuditSearchRequest request) {
        Map<String, Object> wanted = new HashMap<>();
        if (request.action() != null) {
            wanted.put("action", request.action());
        }
        if (request.userId() != null) {
            wanted.put("userId", request.userId());
        }
        if (request.subjectId() != null) {
            wanted.put("subjectId", request.subjectId());
        }
        if (request.storeId() != null) {
            wanted.put("storeId", request.storeId());
        }
        return wanted;
    }

    private String nameOf(UUID userId, Map<UUID, String> names) {
        if (userId == null) {
            return null;
        }
        return names.computeIfAbsent(userId, id -> users.displayNameOf(id).orElse(null));
    }
}
