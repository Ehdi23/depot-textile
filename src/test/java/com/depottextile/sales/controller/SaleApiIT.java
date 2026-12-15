package com.depottextile.sales.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.sales.SaleCompleted;
import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
@RecordApplicationEvents
class SaleApiIT {

    private static final String SHIRT_BARCODE = "6130000000501";
    private static final String NO_SESSION =
            "Aucune session n'est ouverte sur cette caisse : ouvrez la caisse avant de vendre.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationEvents events;

    private ShopFixture shop;
    private UUID store;
    private UUID register;
    private UUID shirt;
    private UUID dress;
    private UUID session;

    @BeforeEach
    void openShop() throws Exception {
        shop = new ShopFixture(mockMvc);
        store = shop.store("ALG1");
        register = shop.register(store, "C1");
        shirt = shop.variant("SHIRT-M", SHIRT_BARCODE, "1500.00");
        dress = shop.variant("DRESS-M", "6130000000502", "2500.00");
        shop.stock(shirt, store, 5);
        shop.stock(dress, store, 1);
        session = shop.openSession(register, "5000.00");
    }

    @Test
    void aScanSentAgainWithTheSameRequestIdCountsTheArticleOnce() throws Exception {
        UUID sale = openSale(register);
        UUID requestId = UUID.randomUUID();

        scanAgain(sale, requestId, SHIRT_BARCODE).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].quantity").value(1));
        scanAgain(sale, requestId, SHIRT_BARCODE).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].quantity").value(1))
                .andExpect(jsonPath("$.total").value(1500.00));
        scan(sale, SHIRT_BARCODE).andExpect(jsonPath("$.lines[0].quantity").value(2));

        mockMvc.perform(post("/api/sales/{id}/lines", sale).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scan\": \"%s\"}".formatted(SHIRT_BARCODE)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.lines[0].quantity").value(2));
    }

    @Test
    void aRequestIdThatServedOnAnotherSaleIsRefusedAndAddsNothing() throws Exception {
        UUID first = openSale(register);
        UUID requestId = UUID.randomUUID();
        scanAgain(first, requestId, SHIRT_BARCODE).andExpect(status().isOk());
        pay(first, "1500.00", "0").andExpect(status().isOk());
        UUID second = openSale(register);

        scanAgain(second, requestId, SHIRT_BARCODE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette demande a déjà servi pour une autre vente."));

        mockMvc.perform(get("/api/sales/{id}", second).with(role("CASHIER")))
                .andExpect(jsonPath("$.lines.length()").value(0));
    }

    @Test
    void aRefusedScanCanBeSentAgainWithTheSameRequestId() throws Exception {
        UUID sale = openSale(register);
        UUID requestId = UUID.randomUUID();
        scanAgain(sale, requestId, "inconnu").andExpect(status().isNotFound());

        scanAgain(sale, requestId, SHIRT_BARCODE).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].quantity").value(1));
    }

    @Test
    void startingASaleTwiceGivesTheSameEmptySaleUntilAnArticleIsInIt() throws Exception {
        UUID first = openSale(register);

        assertThat(openSale(register)).isEqualTo(first);
        scan(first, SHIRT_BARCODE).andExpect(status().isOk());
        UUID second = openSale(register);

        assertThat(second).isNotEqualTo(first);
        assertThat(openSale(register)).isEqualTo(second);
        mockMvc.perform(get("/api/sales/{id}", first).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.lines.length()").value(1));
    }

    @Test
    void anEmptySaleIsNotSharedWithAnotherRegisterOrAnotherCashierAndNotReusedOnceClosed() throws Exception {
        UUID otherRegister = shop.register(store, "C2");
        shop.openSession(otherRegister, "0");
        UUID mine = openSale(register);

        assertThat(openSale(otherRegister)).isNotEqualTo(mine);
        String ofAnotherCashier = mockMvc.perform(post("/api/sales")
                        .with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_CASHIER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\"}".formatted(register)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(ofAnotherCashier, "$.id")).isNotEqualTo(mine.toString());

        mockMvc.perform(delete("/api/sales/{id}", mine).with(role("CASHIER"))).andExpect(status().isOk());
        assertThat(openSale(register)).isNotEqualTo(mine);
    }

    @Test
    void refusesToStartASaleOnARegisterWhoseSessionIsNotOpen() throws Exception {
        UUID closedRegister = shop.register(store, "C2");

        mockMvc.perform(post("/api/sales").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\"}".formatted(closedRegister)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NO_SESSION));
    }

    @Test
    void refusesToPayOnceTheSessionIsClosedAndLeavesTheStockAndTheSaleUntouched() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);
        mockMvc.perform(post("/api/cash-sessions/{id}/closing", session).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"countedCash\": 5000}"))
                .andExpect(status().isOk());

        pay(sale, "1500.00", "0").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NO_SESSION));
        pay(sale, "100.00", "0").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Paiement insuffisant : il manque 1400.00."));

        expectStock(shirt, 5);
        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.cashSessionId").isEmpty());
        assertThat(events.stream(SaleCompleted.class)).isEmpty();
    }

    @Test
    void aPaidSaleCarriesTheSessionDuringWhichItWasPaid() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);

        pay(sale, "1500.00", "0").andExpect(status().isOk())
                .andExpect(jsonPath("$.cashSessionId").value(session.toString()));
    }

    @Test
    void cashSaleGivesChangeAndReducesTheStockOfTheStoreWithAMovement() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].productName").value("Article SHIRT-M"))
                .andExpect(jsonPath("$.lines[0].unitPrice").value(1500.00))
                .andExpect(jsonPath("$.lines[0].insufficientStock").value(false));
        scan(sale, shirt.toString()).andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].quantity").value(2))
                .andExpect(jsonPath("$.lines[0].lineTotal").value(3000.00));
        scan(sale, "DRESS-M").andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.total").value(5500.00));

        pay(sale, "6000.00", "0").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.number").isNotEmpty())
                .andExpect(jsonPath("$.paymentMode").value("CASH"))
                .andExpect(jsonPath("$.changeGiven").value(500.00))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        expectStock(shirt, 3);
        expectStock(dress, 0);
        mockMvc.perform(get("/api/stock/movements").param("variantId", shirt.toString())
                        .param("sort", "quantity,asc").with(role("MANAGER")))
                .andExpect(jsonPath("$.content[0].type").value("SALE"))
                .andExpect(jsonPath("$.content[0].quantity").value(-2))
                .andExpect(jsonPath("$.content[0].storeId").value(store.toString()))
                .andExpect(jsonPath("$.content[0].documentType").value("SALE"))
                .andExpect(jsonPath("$.content[0].documentId").value(sale.toString()))
                .andExpect(jsonPath("$.content[0].userId").value(ShopFixture.USER_ID.toString()));
        assertThat(events.stream(SaleCompleted.class)).singleElement().satisfies(event -> {
            assertThat(event.saleId()).isEqualTo(sale);
            assertThat(event.total()).isEqualByComparingTo("5500.00");
            assertThat(event.cashAmount()).isEqualByComparingTo("5500.00");
            assertThat(event.cardAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        });
    }

    @Test
    void acceptsCardAndMixedPayments() throws Exception {
        UUID byCard = openSale(register);
        scan(byCard, SHIRT_BARCODE);
        pay(byCard, null, "1500.00").andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentMode").value("CARD"))
                .andExpect(jsonPath("$.changeGiven").value(0));

        UUID mixed = openSale(register);
        scan(mixed, SHIRT_BARCODE);
        pay(mixed, "1000.00", "1000.00").andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentMode").value("MIXED"))
                .andExpect(jsonPath("$.changeGiven").value(500.00));
        assertThat(events.stream(SaleCompleted.class)).last().satisfies(event -> {
            assertThat(event.cashAmount()).isEqualByComparingTo("500.00");
            assertThat(event.cardAmount()).isEqualByComparingTo("1000.00");
        });
    }

    @Test
    void refusesPaymentThatDoesNotCoverTheTotalOrACardAmountAboveIt() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);

        pay(sale, "1000.00", "0").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Paiement insuffisant : il manque 500.00."));
        pay(sale, "0", "2000.00").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le montant par carte dépasse le total de la vente."));
        pay(sale, "-1", "0").andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("OPEN"));
        expectStock(shirt, 5);
        UUID empty = openSale(register);
        pay(empty, "100.00", "0").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente ne contient aucun article."));
    }

    @Test
    void refusesAnArticleWithoutEnoughStock() throws Exception {
        UUID sale = openSale(register);
        scan(sale, "DRESS-M").andExpect(status().isOk());

        scan(sale, "DRESS-M").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Stock insuffisant : 1 disponible(s) dans cette boutique."));
        UUID line = lineOf(sale);
        mockMvc.perform(put("/api/sales/{id}/lines/{line}", sale, line).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\": 2}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.lines[0].quantity").value(1));
    }

    @Test
    void refusesPaymentWhenTheStockWasSoldElsewhereSinceTheScanAndNeverGoesNegative() throws Exception {
        UUID first = openSale(register);
        scan(first, "DRESS-M").andExpect(status().isOk());
        mockMvc.perform(post("/api/sales/{id}/hold", first).with(role("CASHIER"))).andExpect(status().isOk());
        UUID second = openSale(register);
        scan(second, "DRESS-M").andExpect(status().isOk());
        pay(second, "2500.00", "0").andExpect(status().isOk());

        resume(first, register).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].insufficientStock").value(true));
        pay(first, "2500.00", "0").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Stock insuffisant : 0 disponible(s) dans cette boutique."));

        expectStock(dress, 0);
        mockMvc.perform(get("/api/sales/{id}", first).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void changesAndRemovesLinesWhileTheSaleIsOpen() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);
        UUID line = lineOf(sale);

        mockMvc.perform(put("/api/sales/{id}/lines/{line}", sale, line).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\": 3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4500.00));
        mockMvc.perform(put("/api/sales/{id}/lines/{line}", sale, line).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\": 0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/api/sales/{id}/lines/{line}", sale, UUID.randomUUID()).with(role("CASHIER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Ligne de vente introuvable."));
        mockMvc.perform(delete("/api/sales/{id}/lines/{line}", sale, line).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(0))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void holdsASaleThenResumesAndPaysIt() throws Exception {
        UUID sale = openSale(register);
        mockMvc.perform(post("/api/sales/{id}/hold", sale).with(role("CASHIER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente ne contient aucun article."));
        scan(sale, SHIRT_BARCODE);

        mockMvc.perform(post("/api/sales/{id}/hold", sale).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"label\": \"Cliente robe\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HELD"))
                .andExpect(jsonPath("$.holdLabel").value("Cliente robe"));
        scan(sale, SHIRT_BARCODE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente n'est plus en cours."));
        pay(sale, "1500.00", "0").andExpect(status().isConflict());
        expectStock(shirt, 5);
        mockMvc.perform(get("/api/sales/held").param("storeId", store.toString()).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(sale.toString()))
                .andExpect(jsonPath("$.content[0].holdLabel").value("Cliente robe"))
                .andExpect(jsonPath("$.content[0].total").value(1500.00));

        resume(sale, register).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.holdLabel").doesNotExist());
        resume(sale, register).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente n'est pas en attente."));
        pay(sale, "1500.00", "0").andExpect(status().isOk());
        expectStock(shirt, 4);
    }

    @Test
    void aSaleHeldTwiceKeepsItsFirstLabel() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);
        hold(sale, "Cliente robe").andExpect(status().isOk());

        hold(sale, "Autre nom").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente n'est plus en cours."));

        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("HELD"))
                .andExpect(jsonPath("$.holdLabel").value("Cliente robe"));
    }

    @Test
    void aHeldSaleIsListedAndResumedOnlyOnTheRegisterThatHeldIt() throws Exception {
        UUID otherRegister = shop.register(store, "C2");
        shop.openSession(otherRegister, "0");
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);
        hold(sale, "Cliente robe").andExpect(status().isOk());

        resume(sale, otherRegister).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente est en attente sur une autre caisse."));
        mockMvc.perform(post("/api/sales/{id}/resume", sale).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/sales/{id}/resume", sale).with(role("CASHIER")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/sales/held").param("storeId", shop.store("ALG2").toString())
                        .param("registerId", register.toString()).with(role("CASHIER")))
                .andExpect(jsonPath("$.page.totalElements").value(0));

        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("HELD"));
        heldOn(otherRegister).andExpect(jsonPath("$.page.totalElements").value(0));
        heldOn(register).andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(sale.toString()));
        resume(sale, register).andExpect(status().isOk());
        heldOn(register).andExpect(jsonPath("$.page.totalElements").value(0));
    }

    @Test
    void heldSalesAreListedOldestFirstWhateverSortIsAsked() throws Exception {
        UUID first = openSale(register);
        scan(first, "DRESS-M");
        hold(first, "Robe").andExpect(status().isOk());
        UUID second = openSale(register);
        scan(second, SHIRT_BARCODE);
        hold(second, "Chemise").andExpect(status().isOk());

        for (String sort : List.of("total,asc", "lines", "total,ignorecase", "inconnu")) {
            heldOn(register, sort).andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].id").value(first.toString()))
                    .andExpect(jsonPath("$.content[1].id").value(second.toString()));
            mockMvc.perform(get("/api/sales/held").param("storeId", store.toString()).param("sort", sort)
                            .with(role("CASHIER")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].id").value(first.toString()));
        }
        mockMvc.perform(get("/api/sales/held").param("storeId", store.toString()).param("registerId",
                        register.toString()).param("size", "1").param("page", "1").with(role("CASHIER")))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(second.toString()));
    }

    @Test
    void closingAgainASessionAlreadyClosedSaysSoEvenWhenTheRegisterHoldsASaleSince() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);
        close(session).andExpect(status().isOk());
        shop.openSession(register, "0");
        hold(sale, "Lendemain").andExpect(status().isOk());

        close(session).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette session de caisse est clôturée."));
    }

    @Test
    void aRegisterIsNotClosedWhileOneOfItsSalesIsHeld() throws Exception {
        UUID otherRegister = shop.register(store, "C2");
        UUID otherSession = shop.openSession(otherRegister, "0");
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);
        hold(sale, null).andExpect(status().isOk());

        close(session).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Clôture impossible : des ventes sont en attente sur "
                        + "cette caisse. Reprenez-les pour les payer ou les abandonner."));
        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("OPEN"));
        close(otherSession).andExpect(status().isOk());

        mockMvc.perform(delete("/api/sales/{id}", sale).with(role("CASHIER"))).andExpect(status().isOk());
        close(session).andExpect(status().isOk());
    }

    @Test
    void aSaleIsNotHeldOnceItsRegisterIsClosed() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);
        close(session).andExpect(status().isOk());

        hold(sale, "Trop tard").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NO_SESSION));

        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void abandonsAnUnpaidSaleWithoutTouchingTheStockButNeverAPaidOne() throws Exception {
        UUID abandoned = openSale(register);
        scan(abandoned, SHIRT_BARCODE);
        mockMvc.perform(delete("/api/sales/{id}", abandoned).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABANDONED"));
        expectStock(shirt, 5);

        UUID paid = openSale(register);
        scan(paid, SHIRT_BARCODE);
        pay(paid, "1500.00", "0").andExpect(status().isOk());
        mockMvc.perform(delete("/api/sales/{id}", paid).with(role("CASHIER")))
                .andExpect(status().isConflict());
        scan(paid, SHIRT_BARCODE).andExpect(status().isConflict());
    }

    @Test
    void receiptCarriesTheStoreTemplateTheLinesAndThePayment() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);
        mockMvc.perform(get("/api/sales/{id}/receipt", sale).with(role("CASHIER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente n'est pas encore validée."));
        pay(sale, "2000.00", "0");

        mockMvc.perform(get("/api/sales/{id}/receipt", sale).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saleNumber").isNotEmpty())
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andExpect(jsonPath("$.storeName").value("Boutique ALG1"))
                .andExpect(jsonPath("$.storeAddress").value("12 rue Didouche"))
                .andExpect(jsonPath("$.storePhone").value("021 00 00 00"))
                .andExpect(jsonPath("$.receiptHeader").value("Bienvenue"))
                .andExpect(jsonPath("$.receiptFooter").value("Merci"))
                .andExpect(jsonPath("$.registerCode").value("C1"))
                .andExpect(jsonPath("$.lines[0].productName").value("Article SHIRT-M"))
                .andExpect(jsonPath("$.lines[0].size").value("M"))
                .andExpect(jsonPath("$.lines[0].quantity").value(1))
                .andExpect(jsonPath("$.lines[0].lineTotal").value(1500.00))
                .andExpect(jsonPath("$.total").value(1500.00))
                .andExpect(jsonPath("$.cashReceived").value(2000.00))
                .andExpect(jsonPath("$.changeGiven").value(500.00))
                .andExpect(jsonPath("$.paymentMode").value("CASH"));
    }

    @Test
    void refusesUnknownRegistersArticlesAndCallers() throws Exception {
        mockMvc.perform(post("/api/sales").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\"}".formatted(UUID.randomUUID())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La caisse indiquée n'existe pas."));
        mockMvc.perform(post("/api/sales").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/sales/held").param("storeId", store.toString()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/sales/{id}", UUID.randomUUID()).with(role("CASHIER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Vente introuvable."));

        UUID sale = openSale(register);
        scan(sale, "inconnu").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Aucun article ne correspond à ce code."));

        mockMvc.perform(put("/api/stores/{id}/registers/{register}", store, register).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"C1\", \"name\": \"Caisse C1\", \"active\": false}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/sales").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\"}".formatted(register)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette caisse ou sa boutique est désactivée."));
    }

    @Test
    void refusesAnArticleThatWasDeactivated() throws Exception {
        UUID product = productOf("Article SHIRT-M");
        mockMvc.perform(put("/api/products/{id}/variants/{variant}", product, shirt).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\": \"M\", \"colour\": \"Noir\", \"barcode\": \"%s\", \"active\": false}"
                                .formatted(SHIRT_BARCODE)))
                .andExpect(status().isOk());
        UUID sale = openSale(register);

        scan(sale, SHIRT_BARCODE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cet article n'est plus en vente."));
        scan(sale, shirt.toString()).andExpect(status().isConflict());

        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.lines.length()").value(0));
        expectStock(shirt, 5);
    }

    @Test
    void aPaidSaleKeepsTheLabelItWasSoldUnderWhenTheVariantIsRelabelledAndTheStockStaysWithIt() throws Exception {
        UUID sold = openSale(register);
        scan(sold, SHIRT_BARCODE);
        pay(sold, "1500.00", "0").andExpect(status().isOk());
        UUID held = openSale(register);
        scan(held, SHIRT_BARCODE).andExpect(jsonPath("$.lines[0].size").value("M"));

        mockMvc.perform(put("/api/products/{id}/variants/{variant}", productOf("Article SHIRT-M"), shirt)
                        .with(role("MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\": \"L\", \"colour\": \"Rouge\", \"barcode\": \"%s\", \"active\": true}"
                                .formatted(SHIRT_BARCODE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(shirt.toString()))
                .andExpect(jsonPath("$.sku").value("SHIRT-M"));

        mockMvc.perform(get("/api/sales/{id}/receipt", sold).with(role("CASHIER")))
                .andExpect(jsonPath("$.lines[0].size").value("M"))
                .andExpect(jsonPath("$.lines[0].colour").value("Noir"));
        mockMvc.perform(get("/api/sales/{id}", held).with(role("CASHIER")))
                .andExpect(jsonPath("$.lines[0].size").value("M"))
                .andExpect(jsonPath("$.lines[0].colour").value("Noir"));
        expectStock(shirt, 4);
        mockMvc.perform(get("/api/stock/movements").param("variantId", shirt.toString()).with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(2));
        UUID next = openSale(register);
        scan(next, SHIRT_BARCODE).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].variantId").value(shirt.toString()))
                .andExpect(jsonPath("$.lines[0].size").value("L"))
                .andExpect(jsonPath("$.lines[0].colour").value("Rouge"));
    }

    @Test
    void refusesAnArticleWhoseProductWasDeactivated() throws Exception {
        mockMvc.perform(put("/api/products/{id}", productOf("Article DRESS-M")).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "Article DRESS-M", "purchasePrice": 100.00, "salePrice": 2500.00,
                                 "alertThreshold": 0, "active": false}
                                """))
                .andExpect(status().isOk());
        UUID sale = openSale(register);

        scan(sale, "DRESS-M").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cet article n'est plus en vente."));
        scan(sale, SHIRT_BARCODE).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(1));
    }

    @Test
    void refusesASaleOnARegisterWhoseStoreIsDeactivated() throws Exception {
        mockMvc.perform(put("/api/stores/{id}", store).with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"ALG1\", \"name\": \"Boutique ALG1\", \"active\": false}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/sales").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\"}".formatted(register)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette caisse ou sa boutique est désactivée."));
    }

    @Test
    void refusesToRemoveALineFromAHeldSale() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);
        UUID line = lineOf(sale);
        mockMvc.perform(post("/api/sales/{id}/hold", sale).with(role("CASHIER"))).andExpect(status().isOk());

        mockMvc.perform(delete("/api/sales/{id}/lines/{line}", sale, line).with(role("CASHIER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente n'est plus en cours."));

        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.total").value(1500.00));
    }

    @Test
    void aSaleThatIsNoLongerOpenSaysSoBeforeLookingAtTheArticleOrTheStock() throws Exception {
        UUID sale = openSale(register);
        scan(sale, SHIRT_BARCODE);
        UUID line = lineOf(sale);
        mockMvc.perform(post("/api/sales/{id}/hold", sale).with(role("CASHIER"))).andExpect(status().isOk());

        scan(sale, "inconnu").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente n'est plus en cours."));
        scan(sale, "DRESS-M").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente n'est plus en cours."));
        mockMvc.perform(put("/api/sales/{id}/lines/{line}", sale, line).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\": 9}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente n'est plus en cours."));
        mockMvc.perform(put("/api/sales/{id}/lines/{line}", sale, UUID.randomUUID()).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\": 2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette vente n'est plus en cours."));
        mockMvc.perform(put("/api/sales/{id}/lines/{line}", sale, line).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\": 2}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].quantity").value(1));
    }

    @Test
    void theLastPieceInStockIsNotShortOfStock() throws Exception {
        UUID sale = openSale(register);

        scan(sale, "DRESS-M").andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].quantity").value(1))
                .andExpect(jsonPath("$.lines[0].insufficientStock").value(false));
    }

    @Test
    void aHeldSaleShowsTheStockSoldElsewhereButAPaidSaleNeverLacksStock() throws Exception {
        UUID held = openSale(register);
        scan(held, "DRESS-M").andExpect(status().isOk());
        mockMvc.perform(post("/api/sales/{id}/hold", held).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].insufficientStock").value(false));
        UUID paid = openSale(register);
        scan(paid, "DRESS-M").andExpect(status().isOk());

        pay(paid, "2500.00", "0").andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].insufficientStock").value(false));

        mockMvc.perform(get("/api/sales/{id}", paid).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.lines[0].insufficientStock").value(false));
        mockMvc.perform(get("/api/sales/{id}", held).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("HELD"))
                .andExpect(jsonPath("$.lines[0].insufficientStock").value(true));
    }

    private UUID openSale(UUID registerId) throws Exception {
        String response = mockMvc.perform(post("/api/sales").with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\"}".formatted(registerId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.total").value(0))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(response, "$.id"));
    }

    private ResultActions scan(UUID sale, String code) throws Exception {
        return mockMvc.perform(post("/api/sales/{id}/lines", sale).with(role("CASHIER"))
                .contentType(MediaType.APPLICATION_JSON).content(scanOf(UUID.randomUUID(), code)));
    }

    private ResultActions scanAgain(UUID sale, UUID requestId, String code) throws Exception {
        return mockMvc.perform(post("/api/sales/{id}/lines", sale).with(role("CASHIER"))
                .contentType(MediaType.APPLICATION_JSON).content(scanOf(requestId, code)));
    }

    private static String scanOf(UUID requestId, String code) {
        return "{\"requestId\": \"%s\", \"scan\": \"%s\"}".formatted(requestId, code);
    }

    private ResultActions pay(UUID sale, String cash, String card) throws Exception {
        return mockMvc.perform(post("/api/sales/{id}/payment", sale).with(role("CASHIER"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"cashReceived": %s, "cardAmount": %s}
                        """.formatted(cash, card)));
    }

    private ResultActions hold(UUID sale, String label) throws Exception {
        String body = label == null ? "{}" : "{\"label\": \"%s\"}".formatted(label);
        return mockMvc.perform(post("/api/sales/{id}/hold", sale).with(role("CASHIER"))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions resume(UUID sale, UUID onRegister) throws Exception {
        return mockMvc.perform(post("/api/sales/{id}/resume", sale).with(role("CASHIER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"registerId\": \"%s\"}".formatted(onRegister)));
    }

    private ResultActions heldOn(UUID onRegister) throws Exception {
        return heldOn(onRegister, "createdAt");
    }

    private ResultActions heldOn(UUID onRegister, String sort) throws Exception {
        return mockMvc.perform(get("/api/sales/held").param("storeId", store.toString())
                .param("registerId", onRegister.toString()).param("sort", sort).with(role("CASHIER")));
    }

    private ResultActions close(UUID cashSession) throws Exception {
        return mockMvc.perform(post("/api/cash-sessions/{id}/closing", cashSession).with(role("CASHIER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"countedCash\": 5000}"));
    }

    private UUID productOf(String name) throws Exception {
        String response = mockMvc.perform(get("/api/products").with(role("MANAGER")))
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(response, "$.content[?(@.name == '%s')].id".formatted(name));
        return UUID.fromString(ids.get(0));
    }

    private UUID lineOf(UUID sale) throws Exception {
        String response = mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(response, "$.lines[0].id"));
    }

    private void expectStock(UUID variant, int quantity) throws Exception {
        mockMvc.perform(get("/api/stock/stores/{id}", store).param("sort", "quantity,desc").with(role("CASHIER")))
                .andExpect(jsonPath("$.content[?(@.variantId == '%s')].quantity".formatted(variant))
                        .value(quantity));
    }
}
