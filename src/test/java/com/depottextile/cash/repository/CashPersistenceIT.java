package com.depottextile.cash.repository;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** What the cash tables themselves must refuse, whatever the code above them does. */
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class CashPersistenceIT {

    private static final UUID USER = UUID.randomUUID();

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aSessionNeedsARegisterThatExists() {
        UUID store = store();

        assertThatThrownBy(() -> session(UUID.randomUUID(), store))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aMovementNeedsASessionThatExists() {
        assertThatThrownBy(() -> movement(UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aSaleCanOnlyPointAtASessionThatExists() {
        UUID store = store();
        UUID register = register(store);
        UUID sale = UUID.randomUUID();
        jdbc.update("""
                insert into sale (id, version, register_id, store_id, cashier_id, status, total, created_at)
                values (?, 0, ?, ?, ?, 'OPEN', 0, current_timestamp)
                """, sale, register, store, USER);

        assertThatThrownBy(() -> jdbc.update("update sale set cash_session_id = ? where id = ?",
                UUID.randomUUID(), sale))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aRequestIdRecordsASingleMovement() {
        UUID store = store();
        UUID session = session(register(store), store);
        UUID requestId = UUID.randomUUID();
        movement(session, requestId);

        assertThatThrownBy(() -> movement(session, requestId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID store() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into store (id, version, code, name, active) values (?, 0, 'PERS1', 'Boutique', true)", id);
        return id;
    }

    private UUID register(UUID store) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into cash_register (id, version, store_id, code, name, active) "
                + "values (?, 0, ?, 'C1', 'Caisse', true)", id, store);
        return id;
    }

    private UUID session(UUID register, UUID store) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into cash_session (id, version, register_id, store_id, open_register_id, status,
                    opening_float, cash_sales, card_sales, sale_count, cash_in, cash_out, opened_by, opened_at)
                values (?, 0, ?, ?, ?, 'OPEN', 0, 0, 0, 0, 0, 0, ?, current_timestamp)
                """, id, register, store, register, USER);
        return id;
    }

    private void movement(UUID session, UUID requestId) {
        jdbc.update("""
                insert into cash_movement (id, session_id, request_id, type, amount, reason, user_id, occurred_at)
                values (?, ?, ?, 'CASH_IN', 10, 'Appoint', ?, current_timestamp)
                """, UUID.randomUUID(), session, requestId, USER);
    }
}
