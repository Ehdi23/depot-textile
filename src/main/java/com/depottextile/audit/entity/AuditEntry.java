package com.depottextile.audit.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Written once: no setter, no column Hibernate would update, and a repository that cannot delete. */
@Entity
@Table(name = "audit_entry")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditEntry {

    private static final ChronoUnit STORED_PRECISION = ChronoUnit.MICROS;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 40)
    private AuditAction action;

    @Column(name = "user_id", updatable = false)
    private UUID userId;

    @Column(name = "store_id", updatable = false)
    private UUID storeId;

    @Column(name = "subject_type", nullable = false, updatable = false, length = 30)
    private String subjectType;

    @Column(name = "subject_id", updatable = false)
    private UUID subjectId;

    @Column(name = "old_value", updatable = false, length = 300)
    private String oldValue;

    @Column(name = "new_value", updatable = false, length = 300)
    private String newValue;

    @Column(updatable = false, length = 300)
    private String reason;

    @Builder
    AuditEntry(Instant occurredAt, AuditAction action, UUID userId, UUID storeId, String subjectType,
            UUID subjectId, String oldValue, String newValue, String reason) {
        this.occurredAt = occurredAt.truncatedTo(STORED_PRECISION);
        this.action = action;
        this.userId = userId;
        this.storeId = storeId;
        this.subjectType = subjectType;
        this.subjectId = subjectId;
        this.oldValue = oldValue;
        this.newValue = newValue;
        this.reason = reason;
    }
}
