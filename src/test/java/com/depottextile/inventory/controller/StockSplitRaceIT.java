package com.depottextile.inventory.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Two screens, or two clicks, split the same lot at the same instant: no piece is counted twice. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class StockSplitRaceIT {

    private static final int CALLERS = 8;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID store;
    private UUID product;
    private UUID lot;

    @BeforeEach
    void receiveALot() throws Exception {
        ShopFixture shop = new ShopFixture(mockMvc);
        store = shop.store("SPLIT1");
        String created = mockMvc.perform(post("/api/products").with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(ShopFixture.identified("""
                                {"name": "Lot", "purchasePrice": 100.00, "salePrice": 900.00, "alertThreshold": 0}
                                """)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        product = UUID.fromString(JsonPath.read(created, "$.id"));
        lot = UUID.fromString(JsonPath.read(created, "$.variants[0].id"));
        shop.stock(lot, store, 36);
    }

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from audit_entry");
        jdbc.update("delete from stock_split_part where split_id in (select id from stock_split where store_id = ?)",
                store);
        jdbc.update("delete from stock_split where store_id = ?", store);
        jdbc.update("delete from stock_movement where store_id = ?", store);
        jdbc.update("delete from stock_level where store_id = ?", store);
        jdbc.update("delete from product_variant where product_id = ?", product);
        jdbc.update("delete from product where id = ?", product);
        jdbc.update("delete from store where id = ?", store);
    }

    @RepeatedTest(3)
    void oneSplitSentManyTimesAtOnceIsRecordedOnce() throws Exception {
        String body = body(UUID.randomUUID(), 10);

        List<MockHttpServletResponse> answers = together(caller -> body);

        assertThat(answers).extracting(MockHttpServletResponse::getStatus).containsOnly(201);
        assertThat(answers).extracting(answer -> answer.getContentAsString(StandardCharsets.UTF_8))
                .containsOnly(answers.get(0).getContentAsString(StandardCharsets.UTF_8))
                .allSatisfy(answer -> assertThat(answer).contains("\"remaining\":26"));
        assertThat(count("stock_split where store_id = ?", store)).isEqualTo(1);
        assertThat(count("stock_movement where type = 'SPLIT' and store_id = ?", store)).isEqualTo(2);
        assertThat(stockOf("size is null")).isEqualTo(26);
        assertThat(stockOf("size = 'M'")).isEqualTo(10);
        assertThat(count("product_variant where product_id = ?", product)).isEqualTo(2);
    }

    @RepeatedTest(3)
    void differentSplitsOfOneLotAtOnceNeverTakeMoreThanItHolds() throws Exception {
        List<MockHttpServletResponse> answers = together(caller -> body(UUID.randomUUID(), 10));

        assertThat(answers).filteredOn(answer -> answer.getStatus() == 201).hasSize(3);
        assertThat(answers).filteredOn(answer -> answer.getStatus() == 409).hasSize(CALLERS - 3)
                .allSatisfy(answer -> assertThat(answer.getContentAsString(StandardCharsets.UTF_8))
                        .contains("Stock insuffisant : 6 disponible(s) dans cette boutique."));
        assertThat(stockOf("size is null")).isEqualTo(6);
        assertThat(stockOf("size = 'M'")).isEqualTo(30);
        assertThat(count("product_variant where product_id = ?", product)).isEqualTo(2);
        assertThat(count("stock_split where store_id = ?", store)).isEqualTo(3);
        assertThat(count("stock_movement where type = 'SPLIT' and store_id = ?", store)).isEqualTo(6);
    }

    @Test
    void aSplitOfMoreThanTheLotHoldsIsRefusedAndLeavesNothingBehind() throws Exception {
        String tooMuch = """
                {"requestId": "%s", "storeId": "%s", "variantId": "%s",
                 "parts": [{"size": "M", "quantity": 12}, {"colour": "Bleu", "quantity": 25}]}
                """.formatted(UUID.randomUUID(), store, lot);

        MockHttpServletResponse answer = mockMvc.perform(post("/api/stock/splits").with(role("MANAGER"))
                .contentType(MediaType.APPLICATION_JSON).content(tooMuch)).andReturn().getResponse();

        assertThat(answer.getStatus()).isEqualTo(409);
        assertThat(answer.getContentAsString(StandardCharsets.UTF_8))
                .contains("Stock insuffisant : 36 disponible(s) dans cette boutique.");
        assertThat(stockOf("size is null")).isEqualTo(36);
        assertThat(count("product_variant where product_id = ?", product)).isEqualTo(1);
        assertThat(count("stock_level where store_id = ?", store)).isEqualTo(1);
        assertThat(count("stock_movement where store_id = ?", store)).isEqualTo(1);
        assertThat(count("stock_split where store_id = ?", store)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from stock_split_part", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from audit_entry where action = 'STOCK_SPLIT'",
                Integer.class)).isZero();
    }

    @Test
    void aSplitReadAgainLaterGivesItsPartsInTheOrderTheyWereAsked() throws Exception {
        String threeParts = """
                {"requestId": "%s", "storeId": "%s", "variantId": "%s",
                 "parts": [{"size": "S", "quantity": 3}, {"size": "M", "quantity": 2}, {"size": "L", "quantity": 1}]}
                """.formatted(UUID.randomUUID(), store, lot);

        String first = mockMvc.perform(post("/api/stock/splits").with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(threeParts))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String again = mockMvc.perform(post("/api/stock/splits").with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(threeParts))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(again, "$.parts[*].size")).containsExactly("S", "M", "L");
        assertThat(again).isEqualTo(first);
        assertThat(jdbc.queryForList("select line_no from stock_split_part p join stock_split s "
                + "on s.id = p.split_id where s.store_id = ? order by p.quantity desc", Integer.class, store))
                .containsExactly(1, 2, 3);
    }

    @Test
    void aSplitOfExactlyWhatTheLotHoldsEmptiesIt() throws Exception {
        mockMvc.perform(post("/api/stock/splits").with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body(UUID.randomUUID(), 36)))
                .andExpect(status().isCreated());

        assertThat(stockOf("size is null")).isZero();
        assertThat(stockOf("size = 'M'")).isEqualTo(36);
    }

    private String body(UUID requestId, int quantity) {
        return """
                {"requestId": "%s", "storeId": "%s", "variantId": "%s",
                 "parts": [{"size": "M", "colour": "Rouge", "quantity": %d}]}
                """.formatted(requestId, store, lot, quantity);
    }

    private int stockOf(String variantCondition) {
        return jdbc.queryForObject("select quantity from stock_level where store_id = ? and variant_id = "
                + "(select id from product_variant where product_id = ? and " + variantCondition + ")",
                Integer.class, store, product);
    }

    private int count(String tableAndCondition, UUID id) {
        return jdbc.queryForObject("select count(*) from " + tableAndCondition, Integer.class, id);
    }

    private List<MockHttpServletResponse> together(IntFunction<String> bodyOf) throws Exception {
        ExecutorService callers = Executors.newFixedThreadPool(CALLERS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> pending = new ArrayList<>();
        for (int caller = 0; caller < CALLERS; caller++) {
            String body = bodyOf.apply(caller);
            pending.add(callers.submit(() -> {
                start.await();
                return mockMvc.perform(post("/api/stock/splits").with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
            }));
        }
        start.countDown();
        List<MockHttpServletResponse> answers = new ArrayList<>();
        for (Future<MockHttpServletResponse> answer : pending) {
            answers.add(answer.get(30, TimeUnit.SECONDS));
        }
        callers.shutdown();
        return answers;
    }
}
