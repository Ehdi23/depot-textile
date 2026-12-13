package com.depottextile.audit.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.audit.repository.AuditEntryRepository;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** No action without its trace: when the journal cannot be written, the action itself is cancelled. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuditFailureIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private AuditEntryRepository entries;

    private final UUID store = UUID.randomUUID();
    private final UUID register = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();
    private final UUID variant = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();

    @BeforeEach
    void aShopWhoseJournalIsBroken() {
        jdbc.update("insert into store (id, version, code, name, active) values (?, 0, 'FAIL1', 'Boutique', true)",
                store);
        jdbc.update("insert into cash_register (id, version, store_id, code, name, active) "
                + "values (?, 0, ?, 'C1', 'Caisse', true)", register, store);
        jdbc.update("insert into product (id, version, reference, name, purchase_price, sale_price, "
                + "alert_threshold, active, created_at, updated_at) values (?, 0, 'FAIL-P', 'Article', 100, 1500, 0, "
                + "true, current_timestamp, current_timestamp)", product);
        jdbc.update("insert into product_variant (id, version, product_id, sku, active, created_at) "
                + "values (?, 0, ?, 'FAIL-SKU', true, current_timestamp)", variant, product);
        jdbc.update("insert into app_user (id, version, username, display_name, password_hash, role, active, "
                + "failed_logins, created_at) values (?, 0, 'fail.user', 'Fail', '{noop}x', 'CASHIER', true, 0, "
                + "current_timestamp)", user);
        when(entries.save(any())).thenThrow(new DataAccessResourceFailureException("the journal cannot be written"));
    }

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from cash_movement where session_id in (select id from cash_session "
                + "where store_id = ?)", store);
        jdbc.update("delete from cash_session where store_id = ?", store);
        jdbc.update("delete from stock_movement where store_id = ?", store);
        jdbc.update("delete from stock_level where store_id = ?", store);
        jdbc.update("delete from cash_register where id = ?", register);
        jdbc.update("delete from store where id = ?", store);
        jdbc.update("delete from product_variant where id = ?", variant);
        jdbc.update("delete from product where id = ?", product);
        jdbc.update("delete from app_user where id = ?", user);
    }

    @Test
    void aStockCorrectionThatCannotBeTracedDoesNotHappen() throws Exception {
        mockMvc.perform(post("/api/stock/corrections").with(role("MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"variantId": "%s", "storeId": "%s", "countedQuantity": 7, "reason": "Inventaire"}
                                """.formatted(variant, store)))
                .andExpect(status().isInternalServerError());

        assertThat(count("stock_movement where store_id = ?", store)).isZero();
        assertThat(jdbc.queryForList("select quantity from stock_level where store_id = ?", Integer.class, store))
                .allMatch(quantity -> quantity == 0);
    }

    @Test
    void aRegisterOpeningThatCannotBeTracedDoesNotHappen() throws Exception {
        mockMvc.perform(post("/api/cash-sessions").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\", \"openingFloat\": 100}".formatted(register)))
                .andExpect(status().isInternalServerError());

        assertThat(count("cash_session where store_id = ?", store)).isZero();
    }

    @Test
    void aPriceOrAnAccountChangeThatCannotBeTracedDoesNotHappen() throws Exception {
        mockMvc.perform(put("/api/products/{id}", product).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "Article", "purchasePrice": 100, "salePrice": 9999, "alertThreshold": 0,
                                 "active": true}
                                """))
                .andExpect(status().isInternalServerError());
        mockMvc.perform(put("/api/users/{id}", user).with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"Fail\", \"role\": \"ADMIN\", \"active\": true}"))
                .andExpect(status().isInternalServerError());

        assertThat(jdbc.queryForObject("select sale_price from product where id = ?", java.math.BigDecimal.class,
                product)).isEqualByComparingTo("1500");
        assertThat(jdbc.queryForObject("select role from app_user where id = ?", String.class, user))
                .isEqualTo("CASHIER");
    }

    @Test
    void aLoginThatCannotBeTracedIsRefusedWhateverItsOutcome() throws Exception {
        for (String secret : new String[] {"x", "pas-le-bon"}) {
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\": \"fail.user\", \"password\": \"%s\"}".formatted(secret)))
                    .andExpect(status().isInternalServerError());
        }
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"fail.nobody\", \"password\": \"x\"}"))
                .andExpect(status().isInternalServerError());
    }

    @Test
    void aCashMovementOrAClosingThatCannotBeTracedDoesNotHappen() throws Exception {
        UUID session = UUID.randomUUID();
        jdbc.update("""
                insert into cash_session (id, version, register_id, store_id, open_register_id, status,
                    opening_float, cash_sales, card_sales, sale_count, cash_in, cash_out, opened_by, opened_at)
                values (?, 0, ?, ?, ?, 'OPEN', 500, 0, 0, 0, 0, 0, ?, current_timestamp)
                """, session, register, store, register, user);

        mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\": \"%s\", \"type\": \"CASH_OUT\", \"amount\": 100, "
                                .formatted(UUID.randomUUID()) + "\"reason\": \"Sacs\"}"))
                .andExpect(status().isInternalServerError());
        mockMvc.perform(post("/api/cash-sessions/{id}/closing", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"countedCash\": 500}"))
                .andExpect(status().isInternalServerError());

        assertThat(count("cash_movement where session_id = ?", session)).isZero();
        assertThat(jdbc.queryForObject("select status from cash_session where id = ?", String.class, session))
                .isEqualTo("OPEN");
        assertThat(jdbc.queryForObject("select cash_out from cash_session where id = ?",
                java.math.BigDecimal.class, session)).isEqualByComparingTo("0");
    }

    private int count(String tableAndCondition, UUID id) {
        return jdbc.queryForObject("select count(*) from " + tableAndCondition, Integer.class, id);
    }
}
