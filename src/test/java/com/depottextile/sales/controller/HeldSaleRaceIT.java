package com.depottextile.sales.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class HeldSaleRaceIT {

    private static final int CALLERS = 8;
    private static final String SHIRT = "6130000000951";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID store;
    private UUID register;
    private UUID variant;
    private UUID session;
    private String sale;

    @BeforeEach
    void startASale() throws Exception {
        ShopFixture shop = new ShopFixture(mockMvc);
        store = shop.store("HOLD1");
        register = shop.register(store, "C1");
        variant = shop.variant("HOLD-SHIRT", SHIRT, "1500.00");
        shop.stock(variant, store, CALLERS);
        session = shop.openSession(register, "0");
        sale = JsonPath.read(mockMvc.perform(json(post("/api/sales"), registerBody()))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mockMvc.perform(json(post("/api/sales/{id}/lines", sale),
                        "{\"requestId\": \"%s\", \"scan\": \"%s\"}".formatted(UUID.randomUUID(), SHIRT)))
                .andExpect(status().isOk());
    }

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from audit_entry where store_id = ?", store);
        jdbc.update("delete from sale_scan where sale_id in (select id from sale where store_id = ?)", store);
        jdbc.update("delete from sale_line where sale_id in (select id from sale where store_id = ?)", store);
        jdbc.update("delete from sale where store_id = ?", store);
        jdbc.update("delete from cash_session where store_id = ?", store);
        jdbc.update("delete from stock_movement where store_id = ?", store);
        jdbc.update("delete from stock_level where store_id = ?", store);
        jdbc.update("delete from cash_register where store_id = ?", store);
        jdbc.update("delete from store where id = ?", store);
        UUID product = jdbc.queryForObject("select product_id from product_variant where id = ?", UUID.class,
                variant);
        jdbc.update("delete from product_variant where id = ?", variant);
        jdbc.update("delete from product where id = ?", product);
    }

    @RepeatedTest(3)
    void oneSaleHeldManyTimesAtOnceIsHeldOnceAndTheOthersAreRefusedWithoutAnyFailure() throws Exception {
        List<Integer> statuses = together(CALLERS, caller -> () -> statusOf(json(
                post("/api/sales/{id}/hold", sale), "{\"label\": \"Cliente %d\"}".formatted(caller))));

        assertThat(statuses).filteredOn(status -> status == 200).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(CALLERS - 1);
        assertThat(statusOfSale()).isEqualTo("HELD");
    }

    @RepeatedTest(3)
    void oneHeldSaleResumedByManyScreensAtOnceIsResumedOnce() throws Exception {
        mockMvc.perform(json(post("/api/sales/{id}/hold", sale), "{}")).andExpect(status().isOk());

        List<Integer> statuses = together(CALLERS, caller -> () -> statusOf(json(
                post("/api/sales/{id}/resume", sale), registerBody())));

        assertThat(statuses).filteredOn(status -> status == 200).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(CALLERS - 1);
        assertThat(statusOfSale()).isEqualTo("OPEN");
    }

    @RepeatedTest(10)
    void holdingASaleWhileItsRegisterClosesNeverLeavesAHeldSaleOnAClosedRegister() throws Exception {
        List<Integer> statuses = together(2, caller -> () -> statusOf(caller == 0
                ? json(post("/api/sales/{id}/hold", sale), "{}")
                : json(post("/api/cash-sessions/{id}/closing", session), "{\"countedCash\": 0}")));

        assertThat(statuses).containsOnly(200, 409).contains(200).contains(409);
        String sessionStatus = jdbc.queryForObject("select status from cash_session where id = ?", String.class,
                session);
        assertThat(List.of(statusOfSale(), sessionStatus)).isIn(List.of("HELD", "OPEN"), List.of("OPEN", "CLOSED"));
    }

    private String registerBody() {
        return "{\"registerId\": \"%s\"}".formatted(register);
    }

    private String statusOfSale() {
        return jdbc.queryForObject("select status from sale where id = ?", String.class, UUID.fromString(sale));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private int statusOf(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    private List<Integer> together(int callerCount, java.util.function.IntFunction<Callable<Integer>> call)
            throws Exception {
        ExecutorService callers = Executors.newFixedThreadPool(callerCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> answers = new ArrayList<>();
        for (int caller = 0; caller < callerCount; caller++) {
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
