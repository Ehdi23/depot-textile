package com.depottextile.catalog.controller;

import static com.depottextile.catalog.controller.CatalogApiTestSupport.manager;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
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

/** The unique constraint of the database does not see a combination that holds a null. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class VariantEditRaceIT {

    private static final int CALLERS = 8;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID product;
    private List<String> variants;

    @BeforeEach
    void createProductWithOneVariantPerCaller() throws Exception {
        String sizes = IntStream.range(0, CALLERS).mapToObj(caller -> "{\"size\": \"T%d\"}".formatted(caller))
                .collect(Collectors.joining(","));
        String created = mockMvc.perform(post("/api/products").with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content(ShopFixture.identified("""
                                {"name": "Lot", "purchasePrice": 100.00, "salePrice": 900.00, "alertThreshold": 0,
                                 "variants": [%s]}
                                """.formatted(sizes))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        product = UUID.fromString(JsonPath.read(created, "$.id"));
        variants = JsonPath.read(created, "$.variants[*].id");
    }

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from audit_entry");
        jdbc.update("delete from product_variant where product_id = ?", product);
        jdbc.update("delete from product where id = ?", product);
    }

    @RepeatedTest(3)
    void variantsRelabelledAtOnceToTheSameSizeAndColourLeaveASingleOneWithIt() throws Exception {
        relabelAllAtOnceTo("{\"size\": \"M\", \"colour\": \"Rouge\", \"active\": true}");

        assertThat(count("size = 'M' and colour = 'Rouge'")).isEqualTo(1);
    }

    @RepeatedTest(3)
    void variantsRelabelledAtOnceToTheSameSizeWithoutColourLeaveASingleOneWithIt() throws Exception {
        relabelAllAtOnceTo("{\"size\": \"M\", \"active\": true}");

        assertThat(count("size = 'M' and colour is null")).isEqualTo(1);
    }

    @RepeatedTest(3)
    void theSameSizeWithoutColourAddedByManyAtOnceIsAddedOnce() throws Exception {
        expectASingleWinner(together(CALLERS, caller -> () -> add("{\"size\": \"M\"}")));

        assertThat(count("size = 'M' and colour is null")).isEqualTo(1);
        assertThat(count("1 = 1")).isEqualTo(CALLERS + 1);
    }

    @RepeatedTest(3)
    void aVariantWithoutSizeOrColourAddedByManyAtOnceIsAddedOnce() throws Exception {
        expectASingleWinner(together(CALLERS, caller -> () -> add("{}")));

        assertThat(count("size is null and colour is null")).isEqualTo(1);
        assertThat(count("1 = 1")).isEqualTo(CALLERS + 1);
    }

    @RepeatedTest(3)
    void addsAndRelabelsToTheSameCombinationAtOnceLeaveASingleVariantWithIt() throws Exception {
        String target = "{\"colour\": \"Rouge\", \"active\": true}";

        expectASingleWinner(together(CALLERS, caller -> () ->
                caller % 2 == 0 ? add(target) : relabel(variants.get(caller), target)));

        assertThat(count("size is null and colour = 'Rouge'")).isEqualTo(1);
    }

    @RepeatedTest(3)
    void variantsStrippedAtOnceOfTheirSizeAndColourLeaveASingleOneWithoutAny() throws Exception {
        relabelAllAtOnceTo("{\"active\": true}");

        assertThat(count("size is null and colour is null")).isEqualTo(1);
    }

    private void relabelAllAtOnceTo(String body) throws Exception {
        expectASingleWinner(together(CALLERS, caller -> () -> relabel(variants.get(caller), body)));

        assertThat(variants).hasSize(CALLERS);
        assertThat(count("1 = 1")).isEqualTo(CALLERS);
    }

    private static void expectASingleWinner(List<MockHttpServletResponse> answers) throws Exception {
        assertThat(answers).filteredOn(answer -> answer.getStatus() == 200 || answer.getStatus() == 201).hasSize(1);
        assertThat(answers).filteredOn(answer -> answer.getStatus() == 409).hasSize(answers.size() - 1);
        for (MockHttpServletResponse answer : answers) {
            if (answer.getStatus() == 409) {
                assertThat(answer.getContentAsString(StandardCharsets.UTF_8))
                        .contains("Ce produit a déjà une variante avec cette taille et cette couleur.");
            }
        }
    }

    private List<MockHttpServletResponse> together(
            int callerCount, IntFunction<Callable<MockHttpServletResponse>> call) throws Exception {
        ExecutorService callers = Executors.newFixedThreadPool(callerCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> pending = new ArrayList<>();
        for (int caller = 0; caller < callerCount; caller++) {
            Callable<MockHttpServletResponse> request = call.apply(caller);
            pending.add(callers.submit(() -> {
                start.await();
                return request.call();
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

    private MockHttpServletResponse relabel(String variant, String body) throws Exception {
        return mockMvc.perform(put("/api/products/{id}/variants/{variantId}", product, variant).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse add(String body) throws Exception {
        return mockMvc.perform(post("/api/products/{id}/variants", product).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse();
    }

    private int count(String condition) {
        return jdbc.queryForObject("select count(*) from product_variant where product_id = ? and " + condition,
                Integer.class, product);
    }
}
