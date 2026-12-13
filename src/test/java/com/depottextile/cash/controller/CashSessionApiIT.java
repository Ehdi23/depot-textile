package com.depottextile.cash.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class CashSessionApiIT {

    private static final String SHIRT = "6130000000601";
    private static final String CLOSED = "Cette session de caisse est clôturée.";
    private static final String NONE_OPEN =
            "Aucune session n'est ouverte sur cette caisse : ouvrez la caisse avant de vendre.";

    @Autowired
    private MockMvc mockMvc;

    private ShopFixture shop;
    private UUID store;
    private UUID register;
    private UUID otherRegister;

    @BeforeEach
    void openShop() throws Exception {
        shop = new ShopFixture(mockMvc);
        store = shop.store("ALG1");
        register = shop.register(store, "C1");
        otherRegister = shop.register(store, "C2");
        shop.stock(shop.variant("SHIRT-M", SHIRT, "1500.00"), store, 20);
    }

    @Test
    void opensASessionThatHoldsItsFloat() throws Exception {
        String response = open(register, "5000.00").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.registerId").value(register.toString()))
                .andExpect(jsonPath("$.storeId").value(store.toString()))
                .andExpect(jsonPath("$.openingFloat").value(5000.00))
                .andExpect(jsonPath("$.expectedCash").value(5000.00))
                .andExpect(jsonPath("$.saleCount").value(0))
                .andExpect(jsonPath("$.openedBy").value(ShopFixture.USER_ID.toString()))
                .andExpect(jsonPath("$.openedAt").isNotEmpty())
                .andExpect(jsonPath("$.closedAt").isEmpty())
                .andExpect(jsonPath("$.countedCash").isEmpty())
                .andExpect(jsonPath("$.openRegisterId").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(response, "$.id");

        mockMvc.perform(get("/api/cash-sessions/open").param("registerId", register.toString())
                        .with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
        mockMvc.perform(get("/api/cash-sessions/{id}", id).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openingFloat").value(5000.00));
    }

    @Test
    void aRegisterHasOneOpenSessionAtMostAndCanOpenAgainOnceClosed() throws Exception {
        UUID first = shop.openSession(register, "5000.00");

        open(register, "100.00").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une session est déjà ouverte sur cette caisse."));
        open(otherRegister, "0").andExpect(status().isCreated());

        close(first, "5000.00").andExpect(status().isOk());
        String second = JsonPath.read(open(register, "200.00").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get("/api/cash-sessions/open").param("registerId", register.toString())
                        .with(role("CASHIER")))
                .andExpect(jsonPath("$.id").value(second))
                .andExpect(jsonPath("$.openingFloat").value(200.00));
    }

    @Test
    void refusesToOpenOnAnUnknownOrDeactivatedRegisterOrWithAnInvalidFloat() throws Exception {
        open(UUID.randomUUID(), "100.00").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La caisse indiquée n'existe pas."));
        open(register, "-1").andExpect(status().isBadRequest());
        open(register, "10.005").andExpect(status().isBadRequest());
        open(register, "12345678901.00").andExpect(status().isBadRequest());
        open(register, "null").andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/cash-sessions").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"openingFloat\": 100}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/stores/{id}/registers/{register}", store, register).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"C1\", \"name\": \"Caisse C1\", \"active\": false}"))
                .andExpect(status().isOk());
        open(register, "100.00").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette caisse ou sa boutique est désactivée."));

        mockMvc.perform(put("/api/stores/{id}", store).with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"ALG1\", \"name\": \"Boutique ALG1\", \"active\": false}"))
                .andExpect(status().isOk());
        open(otherRegister, "100.00").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette caisse ou sa boutique est désactivée."));
        mockMvc.perform(get("/api/cash-sessions/open").param("registerId", otherRegister.toString())
                        .with(role("CASHIER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void salesFeedTheSessionOfTheirRegisterOnly() throws Exception {
        UUID session = shop.openSession(register, "5000.00");
        UUID other = shop.openSession(otherRegister, "1000.00");

        sell(register, "2000.00", "0");
        sell(register, "0", "1500.00");
        sell(register, "1000.00", "1000.00");

        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.saleCount").value(3))
                .andExpect(jsonPath("$.cashSales").value(2000.00))
                .andExpect(jsonPath("$.cardSales").value(2500.00))
                .andExpect(jsonPath("$.expectedCash").value(7000.00));
        mockMvc.perform(get("/api/cash-sessions/{id}", other).with(role("CASHIER")))
                .andExpect(jsonPath("$.saleCount").value(0))
                .andExpect(jsonPath("$.expectedCash").value(1000.00));
    }

    @Test
    void cashInAndOutAreRecordedWithTheirReasonAndMoveTheExpectedCash() throws Exception {
        UUID session = shop.openSession(register, "5000.00");

        move(session, "CASH_IN", "1000.00", "Appoint de monnaie").andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("CASH_IN"))
                .andExpect(jsonPath("$.amount").value(1000.00))
                .andExpect(jsonPath("$.reason").value("Appoint de monnaie"))
                .andExpect(jsonPath("$.sessionId").value(session.toString()))
                .andExpect(jsonPath("$.userId").value(ShopFixture.USER_ID.toString()))
                .andExpect(jsonPath("$.occurredAt").isNotEmpty());
        move(session, "CASH_OUT", "800.00", "  Achat de sacs  ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.reason").value("Achat de sacs"));

        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.cashIn").value(1000.00))
                .andExpect(jsonPath("$.cashOut").value(800.00))
                .andExpect(jsonPath("$.expectedCash").value(5200.00));
        mockMvc.perform(get("/api/cash-sessions/{id}/movements", session).param("sort", "amount,asc")
                        .with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].type").value("CASH_OUT"))
                .andExpect(jsonPath("$.content[1].type").value("CASH_IN"));
    }

    @Test
    void refusesACashOutAboveWhatTheDrawerHoldsAndInvalidMovements() throws Exception {
        UUID session = shop.openSession(register, "500.00");
        UUID other = shop.openSession(otherRegister, "9000.00");

        move(session, "CASH_OUT", "500.01", "Trop").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Sortie impossible : la caisse ne contient que 500.00."));
        move(session, "CASH_OUT", "0", "Rien").andExpect(status().isBadRequest());
        move(session, "CASH_IN", "-5", "Négatif").andExpect(status().isBadRequest());
        move(session, "CASH_IN", "10.00", "   ").andExpect(status().isBadRequest());
        move(session, "LOAN", "10.00", "Type inconnu").andExpect(status().isBadRequest());
        move(session, "CASH_IN", "null", "Sans montant").andExpect(status().isBadRequest());
        move(session, "CASH_IN", "10.005", "Trois décimales").andExpect(status().isBadRequest());
        move(session, "CASH_IN", "12345678901.00", "Onze chiffres").andExpect(status().isBadRequest());
        move(session, "CASH_IN", "10.00", "x".repeat(301)).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\": \"%s\", \"type\": 1, \"amount\": 10, \"reason\": \"Type en chiffre\"}"
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\": \"%s\", \"amount\": 10, \"reason\": \"Sans type\"}"
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\": \"CASH_IN\", \"amount\": 10, \"reason\": \"Sans identifiant\"}"))
                .andExpect(status().isBadRequest());
        move(UUID.randomUUID(), "CASH_IN", "10.00", "Nulle part").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Session de caisse introuvable."));

        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.cashOut").value(0))
                .andExpect(jsonPath("$.expectedCash").value(500.00));
        mockMvc.perform(get("/api/cash-sessions/{id}/movements", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.page.totalElements").value(0));
        mockMvc.perform(get("/api/cash-sessions/{id}/movements", other).with(role("CASHIER")))
                .andExpect(jsonPath("$.page.totalElements").value(0));
        mockMvc.perform(get("/api/cash-sessions/{id}/movements", UUID.randomUUID()).with(role("CASHIER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void aMovementSentAgainWithTheSameRequestIdIsRecordedOnce() throws Exception {
        UUID session = shop.openSession(register, "1000.00");
        UUID other = shop.openSession(otherRegister, "1000.00");
        UUID requestId = UUID.randomUUID();
        String body = movement(requestId, "CASH_OUT", "300.00", "Achat de sacs");

        String first = mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(JsonPath.<String>read(first, "$.id")))
                .andExpect(jsonPath("$.amount").value(300.00));
        mockMvc.perform(post("/api/cash-sessions/{id}/movements", other).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette demande a déjà servi pour une autre session de caisse."));

        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.cashOut").value(300.00))
                .andExpect(jsonPath("$.expectedCash").value(700.00));
        mockMvc.perform(get("/api/cash-sessions/{id}/movements", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.page.totalElements").value(1));
        mockMvc.perform(get("/api/cash-sessions/{id}", other).with(role("CASHIER")))
                .andExpect(jsonPath("$.cashOut").value(0));
    }

    @Test
    void movementsAreListedInTheOrderTheyHappenedAndAcceptAReasonOfThreeHundredCharacters() throws Exception {
        UUID session = shop.openSession(register, "0");
        move(session, "CASH_IN", "900.00", "x".repeat(300)).andExpect(status().isCreated());
        move(session, "CASH_OUT", "100.00", "Ensuite").andExpect(status().isCreated());
        move(session, "CASH_IN", "500.00", "Enfin").andExpect(status().isCreated());

        mockMvc.perform(get("/api/cash-sessions/{id}/movements", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.content[0].amount").value(900.00))
                .andExpect(jsonPath("$.content[1].amount").value(100.00))
                .andExpect(jsonPath("$.content[2].amount").value(500.00));
    }

    @Test
    void aMovementAnswersWithTheAmountAsItIsStored() throws Exception {
        UUID session = shop.openSession(register, "0");

        mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(movement(UUID.randomUUID(), "CASH_IN", "1e2", "Appoint")))
                .andExpect(status().isCreated())
                .andExpect(content().string(containsString("\"amount\":100.00")));
    }

    @Test
    void refusesAMovementThatWouldTakeTheTotalsBeyondWhatCanBeStored() throws Exception {
        UUID session = shop.openSession(register, "0");
        move(session, "CASH_IN", "9999999999.99", "Presque plein").andExpect(status().isCreated());

        move(session, "CASH_IN", "0.01", "Un centime de trop").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Montant trop élevé : le total dépasserait 9999999999.99."));

        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.cashIn").value(9999999999.99));
        mockMvc.perform(get("/api/cash-sessions/{id}/movements", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void closingKeepsTheDifferenceBetweenCountedAndExpectedCash() throws Exception {
        UUID session = shop.openSession(register, "5000.00");
        sell(register, "2000.00", "0");
        move(session, "CASH_IN", "300.00", "Appoint");
        move(session, "CASH_OUT", "800.00", "Achat de sacs");

        close(session, "-1").andExpect(status().isBadRequest());
        close(session, "10.005").andExpect(status().isBadRequest());
        close(session, "12345678901.00").andExpect(status().isBadRequest());
        close(session, "null").andExpect(status().isBadRequest());
        close(session, "5900.00").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.expectedCash").value(6000.00))
                .andExpect(jsonPath("$.countedCash").value(5900.00))
                .andExpect(jsonPath("$.difference").value(-100.00))
                .andExpect(jsonPath("$.closedBy").value(ShopFixture.USER_ID.toString()))
                .andExpect(jsonPath("$.closedAt").isNotEmpty());

        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.difference").value(-100.00));
        mockMvc.perform(get("/api/cash-sessions/open").param("registerId", register.toString())
                        .with(role("CASHIER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(NONE_OPEN));
    }

    @Test
    void aClosedSessionCanNoLongerChange() throws Exception {
        UUID session = shop.openSession(register, "5000.00");
        close(session, "5200.00").andExpect(status().isOk())
                .andExpect(jsonPath("$.difference").value(200.00));

        close(session, "5000.00").andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(CLOSED));
        move(session, "CASH_IN", "10.00", "Trop tard").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(CLOSED));
        move(session, "CASH_OUT", "10.00", "Trop tard").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(CLOSED));
        close(UUID.randomUUID(), "0").andExpect(status().isNotFound());
        mockMvc.perform(get("/api/cash-sessions/{id}", UUID.randomUUID()).with(role("CASHIER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Session de caisse introuvable."));

        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.countedCash").value(5200.00))
                .andExpect(jsonPath("$.difference").value(200.00))
                .andExpect(jsonPath("$.cashIn").value(0));
    }

    @Test
    void theHistoryIsForManagersNewestFirstAndCanBeLimitedToARegister() throws Exception {
        UUID first = shop.openSession(register, "100.00");
        close(first, "100.00");
        UUID second = shop.openSession(register, "200.00");
        shop.openSession(otherRegister, "300.00");

        mockMvc.perform(get("/api/cash-sessions").with(role("CASHIER"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/cash-sessions").with(role("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.content[1].id").value(second.toString()))
                .andExpect(jsonPath("$.content[2].id").value(first.toString()));
        mockMvc.perform(get("/api/cash-sessions").param("registerId", register.toString())
                        .param("sort", "openingFloat,desc").with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(second.toString()))
                .andExpect(jsonPath("$.content[1].id").value(first.toString()));
    }

    @Test
    void everyOperationNeedsAnAuthenticatedCashier() throws Exception {
        UUID session = shop.openSession(register, "100.00");
        String body = "{\"registerId\": \"%s\", \"openingFloat\": 0}".formatted(otherRegister);

        mockMvc.perform(post("/api/cash-sessions").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/cash-sessions").with(role("NONE")).contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("NONE"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/cash-sessions/open").param("registerId", register.toString()).with(role("NONE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/cash-sessions/{id}/movements", session).with(role("NONE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("NONE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(movement(UUID.randomUUID(), "CASH_OUT", "50", "Sans droit")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/cash-sessions/{id}/closing", session).with(role("NONE"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"countedCash\": 0}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/cash-sessions/{id}", session)
                        .with(SecurityMockMvcRequestPostProcessors.anonymous()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.cashOut").value(0));
        mockMvc.perform(get("/api/cash-sessions/open").param("registerId", otherRegister.toString())
                        .with(role("CASHIER")))
                .andExpect(status().isNotFound());
    }

    private ResultActions open(UUID registerId, String openingFloat) throws Exception {
        return mockMvc.perform(post("/api/cash-sessions").with(role("CASHIER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"registerId\": \"%s\", \"openingFloat\": %s}".formatted(registerId, openingFloat)));
    }

    private ResultActions move(UUID session, String type, String amount, String reason) throws Exception {
        return mockMvc.perform(post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(movement(UUID.randomUUID(), type, amount, reason)));
    }

    private static String movement(UUID requestId, String type, String amount, String reason) {
        return "{\"requestId\": \"%s\", \"type\": \"%s\", \"amount\": %s, \"reason\": \"%s\"}"
                .formatted(requestId, type, amount, reason);
    }

    private ResultActions close(UUID session, String countedCash) throws Exception {
        return mockMvc.perform(post("/api/cash-sessions/{id}/closing", session).with(role("CASHIER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"countedCash\": %s}".formatted(countedCash)));
    }

    private void sell(UUID registerId, String cash, String card) throws Exception {
        String sale = JsonPath.read(mockMvc.perform(post("/api/sales").with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\"}".formatted(registerId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/sales/{id}/lines", sale).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\": \"%s\", \"scan\": \"%s\"}".formatted(UUID.randomUUID(), SHIRT)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/sales/{id}/payment", sale).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cashReceived\": %s, \"cardAmount\": %s}".formatted(cash, card)))
                .andExpect(status().isOk());
    }
}
