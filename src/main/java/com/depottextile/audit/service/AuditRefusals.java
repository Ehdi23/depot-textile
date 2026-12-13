package com.depottextile.audit.service;

import com.depottextile.audit.entity.AuditAction;
import com.depottextile.audit.entity.AuditEntry;
import com.depottextile.audit.repository.AuditEntryRepository;
import com.depottextile.shared.RequestRefused;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * An attempt that fails leaves its line too. It is written in a transaction of its own: the one
 * of the action is rolled back, and the line must not go with it.
 */
@Component
@RequiredArgsConstructor
public class AuditRefusals {

    private static final int LONGEST_VALUE = 300;

    private final AuditEntryRepository entries;
    private final Clock clock;

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(RequestRefused event) {
        String request = event.status() + " " + event.method() + " " + event.path();
        entries.save(AuditEntry.builder().occurredAt(clock.instant()).action(actionFor(event.status()))
                .userId(userIdOf(event.callerName())).subjectType("REQUEST")
                .newValue(request.substring(0, Math.min(request.length(), LONGEST_VALUE)))
                .reason(event.reasonKey()).build());
    }

    private static AuditAction actionFor(int status) {
        if (status == HttpStatus.UNAUTHORIZED.value()) {
            return AuditAction.AUTHENTICATION_REFUSED;
        }
        if (status == HttpStatus.FORBIDDEN.value()) {
            return AuditAction.ACCESS_DENIED;
        }
        return status >= HttpStatus.INTERNAL_SERVER_ERROR.value()
                ? AuditAction.ACTION_FAILED
                : AuditAction.ACTION_REFUSED;
    }

    private static UUID userIdOf(String callerName) {
        if (callerName == null) {
            return null;
        }
        try {
            return UUID.fromString(callerName);
        } catch (IllegalArgumentException notAUserOfThisInstallation) {
            return null;
        }
    }
}
