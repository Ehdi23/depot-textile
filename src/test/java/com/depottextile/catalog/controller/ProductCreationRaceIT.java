package com.depottextile.catalog.controller;

import static com.depottextile.catalog.controller.CatalogApiTestSupport.manager;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** A double click, or a retry that crosses the first answer, must not create the article twice. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ProductCreationRaceIT {

    private static final int CALLERS = 8;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final UUID requestId = UUID.randomUUID();

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from audit_entry");
        jdbc.update("delete from product_variant where product_id in "
                + "(select id from product where name = 'Course')");
        jdbc.update("delete from product where name = 'Course'");
    }

    @RepeatedTest(3)
    void oneCreationWithAGeneratedReferenceSentManyTimesAtOnceCreatesOneProduct() throws Exception {
        expectOneProduct(together("""
                {"requestId": "%s", "name": "Course", "purchasePrice": 100.00, "salePrice": 900.00,
                 "alertThreshold": 0, "variants": [{"size": "M"}, {"size": "L"}]}
                """.formatted(requestId)), 2);
    }

    @RepeatedTest(3)
    void oneCreationWithItsReferenceAndBarcodeSentManyTimesAtOnceCreatesOneProduct() throws Exception {
        expectOneProduct(together("""
                {"requestId": "%s", "reference": "RACE-REF", "name": "Course", "purchasePrice": 100.00,
                 "salePrice": 900.00, "alertThreshold": 0, "variants": [{"barcode": "6130000007771"}]}
                """.formatted(requestId)), 1);
    }

    private void expectOneProduct(List<MockHttpServletResponse> answers, int variants) throws Exception {
        assertThat(answers).extracting(MockHttpServletResponse::getStatus).containsOnly(201);
        String first = answers.get(0).getContentAsString(StandardCharsets.UTF_8);
        assertThat(first).contains("\"name\":\"Course\"");
        for (MockHttpServletResponse answer : answers) {
            assertThat(answer.getContentAsString(StandardCharsets.UTF_8)).isEqualTo(first);
        }
        assertThat(jdbc.queryForObject("select count(*) from product where name = 'Course'", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from product where request_id = ?", Integer.class,
                requestId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from product_variant where product_id in "
                + "(select id from product where name = 'Course')", Integer.class)).isEqualTo(variants);
    }

    private List<MockHttpServletResponse> together(String body) throws Exception {
        ExecutorService callers = Executors.newFixedThreadPool(CALLERS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> pending = new ArrayList<>();
        for (int caller = 0; caller < CALLERS; caller++) {
            pending.add(callers.submit(() -> {
                start.await();
                return mockMvc.perform(post("/api/products").with(manager())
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
