package com.depottextile.audit.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class AuditJournalApiIT {

    private static final String ACTOR = ShopFixture.USER_ID.toString();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private ShopFixture shop;
    private UUID store;
    private UUID register;
    private UUID variant;

    @BeforeEach
    void openShop() throws Exception {
        jdbc.update("delete from audit_entry");
        shop = new ShopFixture(mockMvc);
        store = shop.store("AUD1");
        register = shop.register(store, "C1");
        variant = shop.variant("AUD-SHIRT", "6130000000901", "1500.00");
    }

    @Test
    void aStockCorrectionIsTracedWithItsQuantitiesItsReasonAndItsAuthor() throws Exception {
        shop.stock(variant, store, 12);
        correct(9, "Inventaire").andExpect(status().isOk());
        correct(9, "Rien ne change").andExpect(status().isOk());

        journal("STOCK_CORRECTED")
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].action").value("STOCK_CORRECTED"))
                .andExpect(jsonPath("$.content[0].oldValue").value("12"))
                .andExpect(jsonPath("$.content[0].newValue").value("9"))
                .andExpect(jsonPath("$.content[0].reason").value("Inventaire"))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR))
                .andExpect(jsonPath("$.content[0].storeId").value(store.toString()))
                .andExpect(jsonPath("$.content[0].subjectType").value("VARIANT"))
                .andExpect(jsonPath("$.content[0].subjectId").value(variant.toString()))
                .andExpect(jsonPath("$.content[0].occurredAt").isNotEmpty())
                .andExpect(jsonPath("$.content[1].oldValue").value("0"))
                .andExpect(jsonPath("$.content[1].newValue").value("12"));
    }

    @Test
    void aStockSplitIsTracedOnTheLotWithItsStockBeforeAndAfter() throws Exception {
        shop.stock(variant, store, 12);
        String body = """
                {"requestId": "%s", "storeId": "%s", "variantId": "%s",
                 "parts": [{"size": "XXL", "colour": "Vert", "quantity": 5}]}
                """.formatted(UUID.randomUUID(), store, variant);

        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(post("/api/stock/splits").with(role("MANAGER"))
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        }

        journal("STOCK_SPLIT")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].oldValue").value("12"))
                .andExpect(jsonPath("$.content[0].newValue").value("7"))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR))
                .andExpect(jsonPath("$.content[0].storeId").value(store.toString()))
                .andExpect(jsonPath("$.content[0].subjectType").value("VARIANT"))
                .andExpect(jsonPath("$.content[0].subjectId").value(variant.toString()))
                .andExpect(jsonPath("$.content[0].occurredAt").isNotEmpty());
    }

    @Test
    void eachPriceThatChangesIsTracedAndAnUnchangedPriceIsNot() throws Exception {
        UUID product = productOf("Article AUD-SHIRT");

        updateProduct(product, "100.00", "1500.00");
        journal("SALE_PRICE_CHANGED").andExpect(jsonPath("$.page.totalElements").value(0));
        journal("PURCHASE_PRICE_CHANGED").andExpect(jsonPath("$.page.totalElements").value(0));

        updateProduct(product, "100.00", "1800.00");
        updateProduct(product, "120.50", "1800.00");

        journal("SALE_PRICE_CHANGED")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].oldValue").value("1500.00"))
                .andExpect(jsonPath("$.content[0].newValue").value("1800.00"))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR))
                .andExpect(jsonPath("$.content[0].subjectType").value("PRODUCT"))
                .andExpect(jsonPath("$.content[0].subjectId").value(product.toString()));
        journal("PURCHASE_PRICE_CHANGED")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].oldValue").value("100.00"))
                .andExpect(jsonPath("$.content[0].newValue").value("120.50"));
    }

    @Test
    void theLifeOfARegisterSessionIsTraced() throws Exception {
        UUID session = shop.openSession(register, "5000.00");
        UUID requestId = UUID.randomUUID();
        move(session, requestId, "CASH_OUT", "800.00", "Achat de sacs").andExpect(status().isCreated());
        move(session, requestId, "CASH_OUT", "800.00", "Achat de sacs").andExpect(status().isCreated());
        move(session, UUID.randomUUID(), "CASH_IN", "300.00", "Appoint").andExpect(status().isCreated());
        mockMvc.perform(post("/api/cash-sessions/{id}/closing", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"countedCash\": 4400}"))
                .andExpect(status().isOk());

        journal("CASH_SESSION_OPENED")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].newValue").value("5000.00"))
                .andExpect(jsonPath("$.content[0].subjectType").value("CASH_SESSION"))
                .andExpect(jsonPath("$.content[0].subjectId").value(session.toString()))
                .andExpect(jsonPath("$.content[0].storeId").value(store.toString()))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR));
        journal("CASH_TAKEN_OUT")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].newValue").value("800.00"))
                .andExpect(jsonPath("$.content[0].reason").value("Achat de sacs"))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR))
                .andExpect(jsonPath("$.content[0].storeId").value(store.toString()))
                .andExpect(jsonPath("$.content[0].subjectId").value(session.toString()));
        journal("CASH_PUT_IN")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].newValue").value("300.00"))
                .andExpect(jsonPath("$.content[0].reason").value("Appoint"));
        journal("CASH_SESSION_CLOSED")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].oldValue").value("4500.00"))
                .andExpect(jsonPath("$.content[0].newValue").value("4400.00"))
                .andExpect(jsonPath("$.content[0].storeId").value(store.toString()))
                .andExpect(jsonPath("$.content[0].subjectId").value(session.toString()))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR));
    }

    @Test
    void whatHappensToAnAccountIsTracedWithoutAnySecret() throws Exception {
        String password = UUID.randomUUID().toString();
        String user = JsonPath.read(mockMvc.perform(post("/api/users").with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"aud.amina\", \"displayName\": \"Amina\", \"role\": \"CASHIER\", "
                                + "\"password\": \"%s\"}".formatted(password)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        updateUser(user, "MANAGER", true);
        updateUser(user, "MANAGER", true);
        updateUser(user, "MANAGER", false);
        journal("USER_DEACTIVATED").andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].subjectId").value(user));
        journal("USER_REACTIVATED").andExpect(jsonPath("$.page.totalElements").value(0));
        updateUser(user, "MANAGER", true);
        mockMvc.perform(put("/api/users/{id}/password", user).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\": \"%s\"}".formatted(password + "2")))
                .andExpect(status().is2xxSuccessful());
        mockMvc.perform(put("/api/users/{id}/pin", user).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pin\": \"4821\"}"))
                .andExpect(status().is2xxSuccessful());

        journal("USER_CREATED")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].newValue").value("CASHIER"))
                .andExpect(jsonPath("$.content[0].oldValue").isEmpty())
                .andExpect(jsonPath("$.content[0].subjectType").value("USER"))
                .andExpect(jsonPath("$.content[0].subjectId").value(user))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR));
        journal("USER_ROLE_CHANGED")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].oldValue").value("CASHIER"))
                .andExpect(jsonPath("$.content[0].newValue").value("MANAGER"))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR))
                .andExpect(jsonPath("$.content[0].subjectId").value(user));
        journal("USER_DEACTIVATED").andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR));
        journal("USER_REACTIVATED").andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR))
                .andExpect(jsonPath("$.content[0].subjectId").value(user));
        journal("PASSWORD_CHANGED")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].subjectId").value(user))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR))
                .andExpect(jsonPath("$.content[0].oldValue").isEmpty())
                .andExpect(jsonPath("$.content[0].newValue").isEmpty());
        journal("PIN_CHANGED")
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].subjectId").value(user))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR))
                .andExpect(jsonPath("$.content[0].newValue").isEmpty());
        String everything = mockMvc.perform(get("/api/audit-entries").param("size", "200").with(role("MANAGER")))
                .andReturn().getResponse().getContentAsString();
        List<String> texts = JsonPath.read(everything, "$.content[*]['oldValue','newValue','reason']");
        org.assertj.core.api.Assertions.assertThat(everything).doesNotContain(password);
        org.assertj.core.api.Assertions.assertThat(String.valueOf(texts)).contains("MANAGER").doesNotContain("4821");
    }

    @Test
    void theJournalIsReadByManagersNewestFirstAndCanBeFiltered() throws Exception {
        UUID otherStore = shop.store("AUD2");
        shop.stock(variant, store, 5);
        shop.stock(variant, otherStore, 7);
        shop.openSession(register, "100.00");

        mockMvc.perform(get("/api/audit-entries").with(role("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].action").value("CASH_SESSION_OPENED"))
                .andExpect(jsonPath("$.content[2].newValue").value("5"));
        String inTheOtherStore = mockMvc.perform(get("/api/audit-entries").param("storeId", otherStore.toString())
                        .with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].newValue").value("7"))
                .andReturn().getResponse().getContentAsString();
        String instant = JsonPath.read(inTheOtherStore, "$.content[0].occurredAt");
        mockMvc.perform(get("/api/audit-entries").param("storeId", otherStore.toString()).param("from", instant)
                        .with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(1));
        mockMvc.perform(get("/api/audit-entries").param("storeId", otherStore.toString()).param("to", instant)
                        .with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(0));
        mockMvc.perform(get("/api/audit-entries").param("userId", ACTOR).with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(3));
        mockMvc.perform(get("/api/audit-entries").param("userId", UUID.randomUUID().toString())
                        .with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(0));
        mockMvc.perform(get("/api/audit-entries").param("from", "2999-01-01T00:00:00Z").with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(0));
        mockMvc.perform(get("/api/audit-entries").param("to", "2000-01-01T00:00:00Z").with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(0));
        mockMvc.perform(get("/api/audit-entries").param("from", "2000-01-01T00:00:00Z")
                        .param("to", "2999-01-01T00:00:00Z").param("action", "STOCK_CORRECTED")
                        .param("size", "1").with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content.length()").value(1));
        mockMvc.perform(get("/api/audit-entries").param("action", "NOT_AN_ACTION").with(role("MANAGER")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/audit-entries")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/audit-entries").with(role("CASHIER"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/audit-entries").param("action", "ACCESS_DENIED").with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(ACTOR))
                .andExpect(jsonPath("$.content[0].newValue").value("403 GET /api/audit-entries"));
    }

    @Test
    void theJournalOffersNoWayToWriteChangeOrDeleteALine() throws Exception {
        shop.stock(variant, store, 5);
        String id = JsonPath.read(journal("STOCK_CORRECTED").andReturn().getResponse().getContentAsString(),
                "$.content[0].id");

        mockMvc.perform(post("/api/audit-entries").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isMethodNotAllowed());
        for (var request : List.of(put("/api/audit-entries/{id}", id),
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/audit-entries/{id}", id))) {
            mockMvc.perform(request.with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().is4xxClientError());
        }
        journal("STOCK_CORRECTED").andExpect(jsonPath("$.page.totalElements").value(1));
    }

    private ResultActions journal(String action) throws Exception {
        return mockMvc.perform(get("/api/audit-entries").param("action", action).with(role("MANAGER")))
                .andExpect(status().isOk());
    }

    private ResultActions correct(int quantity, String reason) throws Exception {
        return mockMvc.perform(post("/api/stock/corrections").with(role("MANAGER"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"variantId": "%s", "storeId": "%s", "countedQuantity": %d, "reason": "%s"}
                        """.formatted(variant, store, quantity, reason)));
    }

    private ResultActions move(UUID session, UUID requestId, String type, String amount, String reason)
            throws Exception {
        return mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestId\": \"%s\", \"type\": \"%s\", \"amount\": %s, \"reason\": \"%s\"}"
                        .formatted(requestId, type, amount, reason)));
    }

    private void updateProduct(UUID product, String purchasePrice, String salePrice) throws Exception {
        mockMvc.perform(put("/api/products/{id}", product).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "Article AUD-SHIRT", "purchasePrice": %s, "salePrice": %s,
                                 "alertThreshold": 0, "active": true}
                                """.formatted(purchasePrice, salePrice)))
                .andExpect(status().isOk());
    }

    private void updateUser(String user, String newRole, boolean active) throws Exception {
        mockMvc.perform(put("/api/users/{id}", user).with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"Amina\", \"role\": \"%s\", \"active\": %s}"
                                .formatted(newRole, active)))
                .andExpect(status().isOk());
    }

    private UUID productOf(String name) throws Exception {
        String response = mockMvc.perform(get("/api/products").with(role("MANAGER")))
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(response, "$.content[?(@.name == '%s')].id".formatted(name));
        return UUID.fromString(ids.get(0));
    }
}
