package com.depottextile.cash.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Two registers screens, or two clicks, reach the API at the same instant: the cash report must stay exact. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CashSessionRaceIT {

    private static final int CALLERS = 8;
    private static final String SHIRT = "6130000000701";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private ShopFixture shop;
    private UUID store;
    private UUID register;
    private UUID variant;
    private final List<UUID> otherVariants = new ArrayList<>();

    @BeforeEach
    void openShop() throws Exception {
        shop = new ShopFixture(mockMvc);
        store = shop.store("RACE1");
        register = shop.register(store, "C1");
        variant = shop.variant("RACE-SHIRT", SHIRT, "1500.00");
        shop.stock(variant, store, CALLERS);
        for (int article = 0; article < CALLERS; article++) {
            UUID other = shop.variant("RACE-" + article, barcodeOf(article), "1500.00");
            shop.stock(other, store, 1);
            otherVariants.add(other);
        }
    }

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        otherVariants.add(variant);
        jdbc.update("delete from audit_entry where store_id = ?", store);
        jdbc.update("delete from sale_scan where sale_id in (select id from sale where store_id = ?)", store);
        jdbc.update("delete from sale_line where sale_id in (select id from sale where store_id = ?)", store);
        jdbc.update("delete from sale where store_id = ?", store);
        jdbc.update("delete from cash_movement where session_id in (select id from cash_session where store_id = ?)",
                store);
        jdbc.update("delete from cash_session where store_id = ?", store);
        jdbc.update("delete from stock_movement where store_id = ?", store);
        jdbc.update("delete from stock_level where store_id = ?", store);
        jdbc.update("delete from cash_register where store_id = ?", store);
        jdbc.update("delete from store where id = ?", store);
        for (UUID article : otherVariants) {
            UUID product = jdbc.queryForObject("select product_id from product_variant where id = ?", UUID.class,
                    article);
            jdbc.update("delete from product_variant where id = ?", article);
            jdbc.update("delete from product where id = ?", product);
        }
    }

    @RepeatedTest(3)
    void openingCalledByManyAtOnceOpensASingleSession() throws Exception {
        String body = "{\"registerId\": \"%s\", \"openingFloat\": 100}".formatted(register);

        List<String> refusals = java.util.Collections.synchronizedList(new ArrayList<>());
        List<Integer> statuses = together(caller -> () -> {
            MockHttpServletResponse answer = mockMvc.perform(post("/api/cash-sessions")
                            .with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andReturn().getResponse();
            if (answer.getStatus() != 201) {
                refusals.add(answer.getContentAsString(StandardCharsets.UTF_8));
            }
            return answer.getStatus();
        });

        assertThat(statuses).filteredOn(status -> status == 201).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(CALLERS - 1);
        assertThat(refusals).hasSize(CALLERS - 1).allSatisfy(refusal ->
                assertThat(refusal).contains("Une session est déjà ouverte sur cette caisse."));
        assertThat(jdbc.queryForObject("select count(*) from cash_session where register_id = ?", Integer.class,
                register)).isEqualTo(1);
    }

    @RepeatedTest(3)
    void salesOfDifferentArticlesPaidAtTheSameInstantAreAllCountedInTheSession() throws Exception {
        UUID session = shop.openSession(register, "0");
        List<String> sales = new ArrayList<>();
        for (int caller = 0; caller < CALLERS; caller++) {
            String sale = JsonPath.read(mockMvc.perform(post("/api/sales").with(role("CASHIER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"registerId\": \"%s\"}".formatted(register)))
                    .andReturn().getResponse().getContentAsString(), "$.id");
            mockMvc.perform(post("/api/sales/{id}/lines", sale).with(role("CASHIER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(scanOf(barcodeOf(caller))))
                    .andExpect(status().isOk());
            sales.add(sale);
        }

        List<Integer> statuses = together(caller -> () -> mockMvc.perform(
                        post("/api/sales/{id}/payment", sales.get(caller)).with(role("CASHIER"))
                                .contentType(MediaType.APPLICATION_JSON).content("{\"cashReceived\": 2000}"))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).containsOnly(200);
        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.saleCount").value(CALLERS))
                .andExpect(jsonPath("$.cashSales").value(1500.00 * CALLERS))
                .andExpect(jsonPath("$.expectedCash").value(1500.00 * CALLERS));
    }

    @RepeatedTest(3)
    void oneSalePaidManyTimesAtOnceIsPaidOnceAndTheOthersAreRefusedWithoutAnyFailure() throws Exception {
        UUID session = shop.openSession(register, "0");
        String sale = JsonPath.read(mockMvc.perform(post("/api/sales").with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\"}".formatted(register)))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/sales/{id}/lines", sale).with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON).content(scanOf(SHIRT)))
                .andExpect(status().isOk());

        List<Integer> statuses = together(caller -> () -> mockMvc.perform(
                        post("/api/sales/{id}/payment", sale).with(role("CASHIER"))
                                .contentType(MediaType.APPLICATION_JSON).content("{\"cashReceived\": 1500}"))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).filteredOn(status -> status == 200).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(CALLERS - 1);
        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.saleCount").value(1))
                .andExpect(jsonPath("$.cashSales").value(1500.00));
        assertThat(jdbc.queryForObject("select quantity from stock_level where variant_id = ? and store_id = ?",
                Integer.class, variant, store)).isEqualTo(CALLERS - 1);
    }

    @RepeatedTest(3)
    void oneCashOutSentManyTimesAtOnceLeavesTheDrawerOnce() throws Exception {
        UUID session = shop.openSession(register, "1000");
        String body = "{\"requestId\": \"%s\", \"type\": \"CASH_OUT\", \"amount\": 100, \"reason\": \"Sacs\"}"
                .formatted(UUID.randomUUID());

        List<Integer> statuses = together(caller -> () -> mockMvc.perform(
                        post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).containsOnly(201);
        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.cashOut").value(100.00))
                .andExpect(jsonPath("$.expectedCash").value(900.00));
        assertThat(jdbc.queryForObject("select count(*) from cash_movement where session_id = ?", Integer.class,
                session)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from audit_entry where subject_id = ? and action = ?",
                Integer.class, session, "CASH_TAKEN_OUT")).isEqualTo(1);
    }

    @RepeatedTest(3)
    void cashOutsSentAtTheSameInstantNeverTakeMoreThanTheDrawerHolds() throws Exception {
        UUID session = shop.openSession(register, "300");

        List<Integer> statuses = together(caller -> () -> mockMvc.perform(
                        post("/api/cash-sessions/{id}/movements", session).with(role("CASHIER"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"requestId\": \"%s\", \"type\": \"CASH_OUT\", \"amount\": 100, "
                                        .formatted(UUID.randomUUID()) + "\"reason\": \"Sacs\"}"))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).filteredOn(status -> status == 201).hasSize(3);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(CALLERS - 3);
        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.cashOut").value(300.00))
                .andExpect(jsonPath("$.expectedCash").value(0));
        assertThat(jdbc.queryForObject("select count(*) from cash_movement where session_id = ?", Integer.class,
                session)).isEqualTo(3);
    }

    @RepeatedTest(3)
    void closingCalledByManyAtOnceClosesOnceAndTheRegisterCanOpenAgain() throws Exception {
        UUID session = shop.openSession(register, "300");

        List<Integer> statuses = together(caller -> () -> mockMvc.perform(
                        post("/api/cash-sessions/{id}/closing", session).with(role("CASHIER"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"countedCash\": %d}".formatted(300 + caller)))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).filteredOn(status -> status == 200).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(CALLERS - 1);
        mockMvc.perform(get("/api/cash-sessions/{id}", session).with(role("CASHIER")))
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty());
        shop.openSession(register, "0");
    }

    @RepeatedTest(3)
    void oneScanSentManyTimesAtOnceCountsTheArticleOnce() throws Exception {
        shop.openSession(register, "0");
        String sale = JsonPath.read(mockMvc.perform(post("/api/sales").with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\"}".formatted(register)))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String sameScan = scanOf(SHIRT);

        List<Integer> statuses = together(caller -> () -> mockMvc.perform(
                        post("/api/sales/{id}/lines", sale).with(role("CASHIER"))
                                .contentType(MediaType.APPLICATION_JSON).content(sameScan))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).contains(200).containsOnly(200, 409);
        mockMvc.perform(get("/api/sales/{id}", sale).with(role("CASHIER")))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].quantity").value(1))
                .andExpect(jsonPath("$.total").value(1500.00));
    }

    private static String scanOf(String code) {
        return "{\"requestId\": \"%s\", \"scan\": \"%s\"}".formatted(UUID.randomUUID(), code);
    }

    private static String barcodeOf(int article) {
        return "61300000008%02d".formatted(article);
    }

    private List<Integer> together(java.util.function.IntFunction<Callable<Integer>> call) throws Exception {
        ExecutorService callers = Executors.newFixedThreadPool(CALLERS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> answers = new ArrayList<>();
        for (int caller = 0; caller < CALLERS; caller++) {
            Callable<Integer> request = call.apply(caller);
            answers.add(callers.submit(() -> {
                start.await();
                return request.call();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> answer : answers) {
            statuses.add(answer.get(30, TimeUnit.SECONDS));
        }
        callers.shutdown();
        return statuses;
    }
}
