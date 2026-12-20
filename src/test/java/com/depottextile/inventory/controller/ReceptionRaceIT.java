package com.depottextile.inventory.controller;

import static com.depottextile.inventory.controller.ReceptionCalls.CASHIER;
import static com.depottextile.inventory.controller.ReceptionCalls.MANAGER;
import static com.depottextile.inventory.controller.ReceptionCalls.invoiceLine;
import static com.depottextile.inventory.controller.ReceptionCalls.knownProduct;
import static com.depottextile.inventory.controller.ReceptionCalls.newArticle;
import static com.depottextile.inventory.controller.ReceptionCalls.scanBody;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Two screens, or two clicks, work on one reception at the same instant: nothing counts twice. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ReceptionRaceIT {

    private static final int CALLERS = 8;
    private static final String NOT_DRAFT =
            "Cette réception n'est plus un brouillon : elle ne peut plus être modifiée.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private ReceptionCalls calls;
    private UUID store;
    private UUID brand;
    private UUID category;
    private UUID reception;
    private UUID line;

    @BeforeEach
    void receiveAnInvoicedLine() throws Exception {
        calls = new ReceptionCalls(mockMvc);
        store = new ShopFixture(mockMvc).store("RCPT1");
        brand = calls.brand("Marque des courses");
        category = calls.category("Catégorie des courses");
        reception = calls.created(store, "Arrivage");
        line = calls.lineId(calls.invoice(MANAGER, reception, invoiceLine("T-SHIRTS", brand, null, 24, "850.00")), 0);
    }

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        String ofTheStore = " in (select id from reception where store_id = ?)";
        jdbc.update("delete from audit_entry");
        jdbc.update("delete from reception_part where line_id in (select id from reception_line "
                + "where reception_id" + ofTheStore + ")", store);
        jdbc.update("delete from reception_carton where reception_id" + ofTheStore, store);
        jdbc.update("delete from reception_scan where reception_id" + ofTheStore, store);
        jdbc.update("delete from reception_line where reception_id" + ofTheStore, store);
        jdbc.update("delete from reception where store_id = ?", store);
        jdbc.update("delete from stock_movement where store_id = ?", store);
        jdbc.update("delete from stock_level where store_id = ?", store);
        jdbc.update("delete from product_variant where product_id in (select id from product where brand_id = ?)",
                brand);
        jdbc.update("delete from product where brand_id = ?", brand);
        jdbc.update("delete from brand where id = ?", brand);
        jdbc.update("delete from category where id = ?", category);
        jdbc.update("delete from store where id = ?", store);
    }

    @RepeatedTest(3)
    void oneCreationSentManyTimesAtOnceOpensOneReception() throws Exception {
        UUID requestId = UUID.randomUUID();

        List<MockHttpServletResponse> answers = together(CALLERS,
                caller -> calls.create(CASHIER, requestId, store, "Deux écrans"));

        assertThat(answers).extracting(MockHttpServletResponse::getStatus).containsOnly(201);
        assertThat(answers).extracting(ReceptionRaceIT::body).containsOnly(body(answers.get(0)));
        assertThat(count("reception where request_id = ?", requestId)).isEqualTo(1);
        assertThat(count("audit_entry where action = 'RECEPTION_CREATED' and new_value = ?", "Deux écrans"))
                .isEqualTo(1);
    }

    @RepeatedTest(3)
    void oneScanSentManyTimesAtOnceCountsOneCarton() throws Exception {
        String scan = scanBody(UUID.randomUUID(), "900001", brand, null, 12);

        List<MockHttpServletResponse> answers = together(CALLERS, caller -> calls.scan(CASHIER, reception, scan));

        assertThat(answers).extracting(MockHttpServletResponse::getStatus).containsOnly(200);
        assertThat(answers).extracting(ReceptionRaceIT::body)
                .allSatisfy(answer -> assertThat(answer).contains("\"cartons\":{\"count\":1,"));
        assertThat(cartonCount()).isEqualTo(1);
        assertThat(count("reception_scan where reception_id = ?", reception)).isEqualTo(1);
        assertThat(count("reception_carton where reception_id = ?", reception)).isEqualTo(1);
    }

    @RepeatedTest(3)
    void differentCartonsScannedAtOnceAllCountOnTheirInvoiceLine() throws Exception {
        List<MockHttpServletResponse> answers = together(CALLERS, caller -> calls.scan(CASHIER, reception,
                scanBody(UUID.randomUUID(), "90000" + caller, brand, null, 12)));

        assertThat(answers).extracting(MockHttpServletResponse::getStatus).containsOnly(200);
        assertThat(cartonCount()).isEqualTo(CALLERS);
        assertThat(count("reception_line where reception_id = ?", reception)).isEqualTo(1);
        assertThat(count("reception_carton where reception_id = ?", reception)).isEqualTo(CALLERS);
        assertThat(count("reception_scan where reception_id = ?", reception)).isEqualTo(CALLERS);
    }

    @RepeatedTest(3)
    void theSameNewCartonScannedByManyAtOnceOpensOneLineAndCountsEach() throws Exception {
        UUID other = calls.brand("Marque sans facture " + UUID.randomUUID());
        try {
            List<MockHttpServletResponse> answers = together(CALLERS, caller -> calls.scan(CASHIER, reception,
                    scanBody(UUID.randomUUID(), "777", other, null, 6)));

            assertThat(answers).extracting(MockHttpServletResponse::getStatus).containsOnly(200);
            assertThat(jdbc.queryForList("select carton_count from reception_line where reception_id = ? "
                    + "and brand_id = ?", Integer.class, reception, other)).containsExactly(CALLERS);
            assertThat(count("reception_carton where reception_id = ?", reception)).isEqualTo(1);
        } finally {
            jdbc.update("delete from reception_carton where reception_id = ?", reception);
            jdbc.update("delete from reception_line where brand_id = ?", other);
            jdbc.update("delete from brand where id = ?", other);
        }
    }

    @RepeatedTest(3)
    void oneValidationSentManyTimesAtOnceAddsTheStockOnce() throws Exception {
        calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 24)).andExpect(status().isOk());

        List<MockHttpServletResponse> answers = together(CALLERS, caller -> calls.validate(MANAGER, reception));

        assertThat(answers).filteredOn(answer -> answer.getStatus() == 200).hasSize(1)
                .allSatisfy(answer -> assertThat(body(answer)).contains("\"status\":\"VALIDATED\""));
        assertThat(answers).filteredOn(answer -> answer.getStatus() == 409).hasSize(CALLERS - 1)
                .allSatisfy(answer -> assertThat(body(answer)).contains(NOT_DRAFT));
        assertThat(count("product where brand_id = ?", brand)).isEqualTo(1);
        assertThat(count("product_variant where product_id in (select id from product where brand_id = ?)", brand))
                .isEqualTo(1);
        assertThat(jdbc.queryForList("select quantity from stock_level where store_id = ?", Integer.class, store))
                .containsExactly(24);
        assertThat(count("stock_movement where type = 'RECEPTION' and document_id = ?", reception)).isEqualTo(1);
        assertThat(count("audit_entry where action = 'RECEPTION_VALIDATED' and subject_id = ?", reception))
                .isEqualTo(1);
    }

    @RepeatedTest(5)
    void aScanRacingTheValidationLandsBeforeItOrIsRefused() throws Exception {
        calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 24)).andExpect(status().isOk());

        List<MockHttpServletResponse> answers = together(CALLERS, caller -> caller == CALLERS / 2
                ? calls.validate(MANAGER, reception)
                : calls.scan(CASHIER, reception, scanBody(UUID.randomUUID(), "90000" + caller, brand, null, 5)));

        MockHttpServletResponse validation = answers.remove(CALLERS / 2);
        assertThat(answers).extracting(MockHttpServletResponse::getStatus).isSubsetOf(200, 409);
        long landed = answers.stream().filter(answer -> answer.getStatus() == 200).count();
        assertThat(answers).filteredOn(answer -> answer.getStatus() == 409)
                .allSatisfy(answer -> assertThat(body(answer)).contains(NOT_DRAFT));
        assertThat(cartonCount()).isEqualTo((int) landed);
        assertThat(count("reception_carton where reception_id = ?", reception)).isEqualTo((int) landed);
        String status = jdbc.queryForObject("select status from reception where id = ?", String.class, reception);
        if (validation.getStatus() == 200) {
            assertThat(status).isEqualTo("VALIDATED");
            assertThat(landed).isZero();
            assertThat(jdbc.queryForList("select quantity from stock_level where store_id = ?", Integer.class,
                    store)).containsExactly(24);
        } else {
            assertThat(validation.getStatus()).isEqualTo(409);
            assertThat(body(validation)).contains("Toutes les lignes doivent être triées avant la validation.");
            assertThat(status).isEqualTo("DRAFT");
            assertThat(landed).isEqualTo(CALLERS - 1);
            assertThat(count("stock_level where store_id = ?", store)).isZero();
            assertThat(count("product where brand_id = ?", brand)).isZero();
        }
    }

    @Test
    void aValidationThatFailsOnItsWayCreatesNothingAndLeavesTheDraft() throws Exception {
        String created = calls.send("ADMIN", post("/api/products"), """
                {"requestId": "%s", "name": "Jean", "brandId": "%s", "purchasePrice": 100.00, "salePrice": 900.00,
                 "alertThreshold": 0}
                """.formatted(UUID.randomUUID(), brand)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        UUID jean = UUID.fromString(JsonPath.read(created, "$.id"));
        calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 12),
                knownProduct(jean, "L", null, 12)).andExpect(status().isOk());
        activate(jean, false);

        calls.validate(MANAGER, reception).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Le produit « Jean » est désactivé : réactivez-le avant de le recevoir."));

        assertThat(jdbc.queryForList("select name from product where brand_id = ?", String.class, brand))
                .containsExactly("Jean");
        assertThat(count("product_variant where product_id = ?", jean)).isEqualTo(1);
        assertThat(count("stock_movement where store_id = ?", store)).isZero();
        assertThat(count("stock_level where store_id = ?", store)).isZero();
        assertThat(count("audit_entry where action = 'RECEPTION_VALIDATED' and subject_id = ?", reception)).isZero();
        calls.read(MANAGER, reception).andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.validatedAt").doesNotExist())
                .andExpect(jsonPath("$.lines[0].parts.length()").value(2));

        activate(jean, true);
        calls.validate(MANAGER, reception).andExpect(status().isOk());
        assertThat(jdbc.queryForList("select name from product where brand_id = ? order by name", String.class,
                brand)).containsExactly("Jean", "Polo");
        assertThat(jdbc.queryForList("select quantity from stock_level where store_id = ?", Integer.class, store))
                .containsExactly(12, 12);
    }

    @Test
    void theJournalKeepsTheLifeOfAReceptionAndItsRefusedAttempts() throws Exception {
        UUID cancelled = calls.created(store, "À annuler");
        calls.cancel(MANAGER, cancelled).andExpect(status().isOk());
        calls.invoice(MANAGER, reception, invoiceLine("T-SHIRTS", brand, null, 30, "850.00"),
                invoiceLine("POLOS", brand, null, 6, "900.00")).andExpect(status().isOk());
        calls.validate(MANAGER, reception).andExpect(status().isConflict());
        for (int index = 0; index < 2; index++) {
            UUID invoiced = calls.lineId(calls.read(MANAGER, reception), index);
            calls.sort(reception, invoiced, 9, newArticle("Polo", "M", null, "2000.00", 9))
                    .andExpect(status().isOk());
        }
        calls.validate(MANAGER, reception).andExpect(status().isOk());
        calls.validate(MANAGER, reception).andExpect(status().isConflict());

        assertThat(journal("RECEPTION_CREATED", reception)).singleElement().satisfies(entry -> {
            assertThat(entry.get("NEW_VALUE")).isEqualTo("Arrivage");
            assertThat(entry.get("USER_ID")).isEqualTo(ShopFixture.USER_ID);
            assertThat(entry.get("STORE_ID")).isEqualTo(store);
            assertThat(entry.get("SUBJECT_TYPE")).isEqualTo("RECEPTION");
            assertThat(entry.get("OCCURRED_AT")).isNotNull();
        });
        assertThat(journal("RECEPTION_INVOICE_REPLACED", reception))
                .extracting(entry -> entry.get("OLD_VALUE") + " -> " + entry.get("NEW_VALUE"))
                .containsExactly("0 -> 1", "1 -> 2");
        assertThat(journal("RECEPTION_INVOICE_REPLACED", reception)).allSatisfy(entry -> {
            assertThat(entry.get("USER_ID")).isEqualTo(ShopFixture.USER_ID);
            assertThat(entry.get("STORE_ID")).isEqualTo(store);
            assertThat(entry.get("SUBJECT_TYPE")).isEqualTo("RECEPTION");
        });
        assertThat(journal("RECEPTION_VALIDATED", reception)).singleElement().satisfies(entry -> {
            assertThat(entry.get("NEW_VALUE")).isEqualTo("18");
            assertThat(entry.get("USER_ID")).isEqualTo(ShopFixture.USER_ID);
            assertThat(entry.get("STORE_ID")).isEqualTo(store);
            assertThat(entry.get("SUBJECT_TYPE")).isEqualTo("RECEPTION");
        });
        assertThat(journal("RECEPTION_CANCELLED", cancelled)).singleElement().satisfies(entry -> {
            assertThat(entry.get("USER_ID")).isEqualTo(ShopFixture.USER_ID);
            assertThat(entry.get("STORE_ID")).isEqualTo(store);
            assertThat(entry.get("SUBJECT_TYPE")).isEqualTo("RECEPTION");
        });
        assertThat(journal("RECEPTION_CANCELLED", reception)).isEmpty();
        assertThat(jdbc.queryForList("select reason from audit_entry where action = 'ACTION_REFUSED' "
                + "and user_id = ? and new_value = ? order by occurred_at", String.class, ShopFixture.USER_ID,
                "409 POST /api/receptions/" + reception + "/validation"))
                .containsExactly("inventory.reception.not-sorted", "inventory.reception.not-draft");
    }

    @Test
    void linesAndPartsAreReadBackInTheOrderTheyWereEntered() throws Exception {
        List<String> labels = List.of("F", "B", "E", "A", "D", "C");
        calls.invoice(MANAGER, reception, labels.stream()
                .map(label -> invoiceLine(label, brand, null, 24, "850.00")).toArray(String[]::new))
                .andExpect(status().isOk());
        UUID last = calls.lineId(calls.read(MANAGER, reception), 5);
        calls.sort(reception, last, null, labels.stream()
                .map(size -> newArticle("Polo", size, null, "2000.00", 1)).toArray(String[]::new))
                .andExpect(status().isOk());

        String read = calls.read(MANAGER, reception).andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(read, "$.lines[*].invoiceLabel")).isEqualTo(labels);
        assertThat(JsonPath.<List<String>>read(read, "$.lines[5].parts[*].size")).isEqualTo(labels);
        assertThat(jdbc.queryForList("select line_no from reception_line where reception_id = ? "
                + "order by line_no", Integer.class, reception)).containsExactly(1, 2, 3, 4, 5, 6);
        assertThat(jdbc.queryForList("select part_no from reception_part where line_id = ? order by part_no",
                Integer.class, last)).containsExactly(1, 2, 3, 4, 5, 6);
    }

    private void activate(UUID product, boolean active) throws Exception {
        calls.send(MANAGER, put("/api/products/{id}", product), """
                {"name": "Jean", "brandId": "%s", "purchasePrice": 100.00, "salePrice": 900.00, "alertThreshold": 0,
                 "active": %s}
                """.formatted(brand, active)).andExpect(status().isOk());
    }

    private List<Map<String, Object>> journal(String action, UUID subject) {
        return jdbc.queryForList("select * from audit_entry where action = ? and subject_id = ? "
                + "order by occurred_at", action, subject);
    }

    private int cartonCount() {
        return jdbc.queryForObject("select carton_count from reception_line where id = ?", Integer.class, line);
    }

    private int count(String tableAndCondition, Object argument) {
        return jdbc.queryForObject("select count(*) from " + tableAndCondition, Integer.class, argument);
    }

    private static String body(MockHttpServletResponse answer) {
        try {
            return answer.getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private List<MockHttpServletResponse> together(int callerCount, Call call) throws Exception {
        ExecutorService callers = Executors.newFixedThreadPool(callerCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> pending = new ArrayList<>();
        for (int caller = 0; caller < callerCount; caller++) {
            int number = caller;
            Callable<MockHttpServletResponse> waiting = () -> {
                start.await();
                return call.send(number).andReturn().getResponse();
            };
            pending.add(callers.submit(waiting));
        }
        start.countDown();
        List<MockHttpServletResponse> answers = new ArrayList<>();
        for (Future<MockHttpServletResponse> answer : pending) {
            answers.add(answer.get(30, TimeUnit.SECONDS));
        }
        callers.shutdown();
        return answers;
    }

    @FunctionalInterface
    private interface Call {

        ResultActions send(int caller) throws Exception;
    }
}
