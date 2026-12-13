package com.depottextile.sales.repository;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** What the table of scans itself must refuse, whatever the code above it does. */
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class SaleScanPersistenceIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aRequestIdIsKeptOnceAndOnlyForASaleThatExists() {
        UUID store = UUID.randomUUID();
        UUID register = UUID.randomUUID();
        UUID sale = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        jdbc.update("insert into store (id, version, code, name, active) values (?, 0, 'SCAN1', 'Boutique', true)",
                store);
        jdbc.update("insert into cash_register (id, version, store_id, code, name, active) "
                + "values (?, 0, ?, 'C1', 'Caisse', true)", register, store);
        jdbc.update("""
                insert into sale (id, version, register_id, store_id, cashier_id, status, total, created_at)
                values (?, 0, ?, ?, ?, 'OPEN', 0, current_timestamp)
                """, sale, register, store, UUID.randomUUID());
        scan(requestId, sale);

        assertThatThrownBy(() -> scan(requestId, sale)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> scan(UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void scan(UUID requestId, UUID sale) {
        jdbc.update("insert into sale_scan (request_id, sale_id, occurred_at) values (?, ?, current_timestamp)",
                requestId, sale);
    }
}
