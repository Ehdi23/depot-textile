package com.depottextile.audit.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** An attempt that fails is not invisible: it leaves a line, written outside the cancelled action. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuditRefusalIT {

    private static final String MARKER = "texte-tape-9f3a";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID store;
    private UUID register;
    private UUID session;

    @BeforeEach
    void openShop() throws Exception {
        ShopFixture shop = new ShopFixture(mockMvc);
        store = shop.store("REF1");
        register = shop.register(store, "C1");
        session = shop.openSession(register, "500.00");
        jdbc.update("delete from audit_entry");
    }

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from audit_entry");
        jdbc.update("delete from cash_movement where session_id = ?", session);
        jdbc.update("delete from cash_session where store_id = ?", store);
        jdbc.update("delete from cash_register where store_id = ?", store);
        jdbc.update("delete from store where id = ?", store);
        jdbc.update("delete from app_user");
    }

    @Test
    void aCallerWithoutTheRightsLeavesALineWithItsNameAndWhatItTried() throws Exception {
        mockMvc.perform(get("/api/audit-entries").with(role("CASHIER"))).andExpect(status().isForbidden());

        assertThat(journal()).singleElement().satisfies(line -> {
            assertThat(line.get("ACTION")).isEqualTo("ACCESS_DENIED");
            assertThat(line.get("USER_ID")).isEqualTo(ShopFixture.USER_ID);
            assertThat(line.get("NEW_VALUE")).isEqualTo("403 GET /api/audit-entries");
            assertThat(line.get("REASON")).isEqualTo("error.access.denied");
            assertThat(line.get("SUBJECT_TYPE")).isEqualTo("REQUEST");
            assertThat(line.get("OCCURRED_AT")).isNotNull();
        });
    }

    @Test
    void aCallWithoutATokenLeavesALineWithoutAuthor() throws Exception {
        mockMvc.perform(get("/api/stock/movements")).andExpect(status().isUnauthorized());

        assertThat(journal()).singleElement().satisfies(line -> {
            assertThat(line.get("ACTION")).isEqualTo("AUTHENTICATION_REFUSED");
            assertThat(line.get("USER_ID")).isNull();
            assertThat(line.get("NEW_VALUE")).isEqualTo("401 GET /api/stock/movements");
            assertThat(line.get("REASON")).isEqualTo("error.authentication.required");
        });
    }

    @Test
    void anActionARuleRefusesLeavesALineWithTheRuleAndDoesNotHappen() throws Exception {
        mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\": \"%s\", \"type\": \"CASH_OUT\", \"amount\": 900, \"reason\": \"%s\"}"
                                .formatted(UUID.randomUUID(), MARKER)))
                .andExpect(status().isConflict());

        assertThat(journal()).singleElement().satisfies(line -> {
            assertThat(line.get("ACTION")).isEqualTo("ACTION_REFUSED");
            assertThat(line.get("USER_ID")).isEqualTo(ShopFixture.USER_ID);
            assertThat(line.get("NEW_VALUE")).isEqualTo("409 POST /api/cash-sessions/" + session + "/movements");
            assertThat(line.get("REASON")).isEqualTo("cash.movement.exceeds-drawer");
        });
        assertThat(jdbc.queryForObject("select count(*) from cash_movement where session_id = ?", Integer.class,
                session)).isZero();
        assertThat(journal().toString()).doesNotContain(MARKER);
    }

    @Test
    void anInvalidOrUnknownRequestLeavesALineWithoutWhatWasTyped() throws Exception {
        mockMvc.perform(post("/api/cash-sessions").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\", \"openingFloat\": -1, \"note\": \"%s\"}"
                                .formatted(register, MARKER)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/cash-sessions/{id}", UUID.randomUUID()).with(role("CASHIER")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/audit-entries").param("action", MARKER).with(role("MANAGER")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"%s\", \"password\": \"\"}".formatted(MARKER)))
                .andExpect(status().isBadRequest());

        assertThat(journal()).extracting(line -> line.get("ACTION")).containsOnly("ACTION_REFUSED").hasSize(4);
        assertThat(journal()).extracting(line -> line.get("REASON")).containsExactly("error.validation",
                "cash.session.not-found", "error.validation", "error.validation");
        assertThat(journal().get(2).get("NEW_VALUE")).isEqualTo("400 GET /api/audit-entries");
        assertThat(journal().get(3).get("USER_ID")).isNull();
        assertThat(journal().toString()).doesNotContain(MARKER);
    }

    @Test
    void aStockRequestForNoProductOrForTooManyLeavesALineEach() throws Exception {
        String tooMany = Stream.generate(UUID::randomUUID).limit(201).map(UUID::toString)
                .collect(Collectors.joining(","));

        mockMvc.perform(get("/api/stock/stores/{id}/products", store).param("productIds", "")
                        .with(role("CASHIER")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/stock/stores/{id}/products", store).param("productIds", tooMany)
                        .with(role("CASHIER")))
                .andExpect(status().isBadRequest());

        assertThat(journal()).extracting(line -> line.get("ACTION")).containsOnly("ACTION_REFUSED").hasSize(2);
        assertThat(journal()).extracting(line -> line.get("REASON"))
                .containsExactly("inventory.products.none", "inventory.products.too-many");
        assertThat(journal()).extracting(line -> line.get("NEW_VALUE"))
                .containsOnly("400 GET /api/stock/stores/" + store + "/products");
        assertThat(journal().get(0).get("USER_ID")).isEqualTo(ShopFixture.USER_ID);
    }

    @Test
    void aRequestTheApiCannotReadOrDoesNotOfferLeavesOneLineEach() throws Exception {
        mockMvc.perform(post("/api/cash-sessions").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": "))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/audit-entries").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isMethodNotAllowed());

        assertThat(journal()).hasSize(2);
        assertThat(journal().get(0).get("NEW_VALUE")).isEqualTo("400 POST /api/cash-sessions");
        assertThat(journal().get(0).get("REASON")).isEqualTo("error.request.unreadable");
        assertThat(journal().get(1).get("NEW_VALUE")).isEqualTo("405 POST /api/audit-entries");
        assertThat(journal().get(1).get("REASON")).asString().contains("HttpRequestMethodNotSupportedException");
        assertThat(journal().get(1).get("USER_ID")).isEqualTo(ShopFixture.USER_ID);
    }

    @Test
    void aRefusedLoginLeavesItsOwnLineAndNoSecondOne() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"ref.inconnu\", \"password\": \"%s\"}".formatted(MARKER)))
                .andExpect(status().isUnauthorized());

        assertThat(journal()).singleElement().satisfies(line ->
                assertThat(line.get("ACTION")).isEqualTo("LOGIN_FAILED"));
        assertThat(journal().toString()).doesNotContain(MARKER).doesNotContain("ref.inconnu");
    }

    @Test
    void aRequestThatSucceedsLeavesNoRefusalLine() throws Exception {
        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/audit-entries").with(role("MANAGER"))).andExpect(status().isOk());

        assertThat(journal()).isEmpty();
    }

    private List<Map<String, Object>> journal() {
        return jdbc.queryForList("select * from audit_entry order by occurred_at, id");
    }
}
