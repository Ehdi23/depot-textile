package com.depottextile.audit.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** What the journal table itself must refuse and allow, whatever the code above it does. */
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class AuditPersistenceIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aLineNeedsItsDateAndItsAction() {
        assertThatThrownBy(() -> jdbc.update("insert into audit_entry (id, occurred_at, action, subject_type) "
                + "values (?, null, 'LOGIN_FAILED', 'USER')", UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("insert into audit_entry (id, occurred_at, action, subject_type) "
                + "values (?, current_timestamp, null, 'USER')", UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aLineOutlivesTheStoreItDescribes() {
        UUID store = UUID.randomUUID();
        UUID line = UUID.randomUUID();
        jdbc.update("insert into store (id, version, code, name, active) values (?, 0, 'GONE1', 'Boutique', true)",
                store);
        jdbc.update("insert into audit_entry (id, occurred_at, action, subject_type, store_id, subject_id) "
                + "values (?, current_timestamp, 'CASH_SESSION_OPENED', 'CASH_SESSION', ?, ?)", line, store, store);

        jdbc.update("delete from store where id = ?", store);

        assertThat(jdbc.queryForObject("select count(*) from audit_entry where id = ?", Integer.class, line))
                .isEqualTo(1);
    }
}
