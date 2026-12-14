package com.depottextile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Guards the demonstration data: a person can log in and sell at once, with a password of their own. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "demo"})
@Transactional
class DemoProfileIT {

    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final String PIN = String.valueOf(ThreadLocalRandom.current().nextInt(1000, 10000));
    private static final String REGISTER = "20000000-0000-0000-0000-000000000001";
    private static final String STORE = "10000000-0000-0000-0000-000000000001";
    private static final String BLACK_SHIRT = "60000000-0000-0000-0000-000000000001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void demoSecrets(DynamicPropertyRegistry registry) {
        registry.add("DEMO_PASSWORD", () -> PASSWORD);
        registry.add("DEMO_PIN", () -> PIN);
    }

    @ParameterizedTest
    @CsvSource({"admin,ADMIN", "responsable,MANAGER", "caissier,CASHIER"})
    void eachDemoAccountLogsInWithThePasswordGivenAtStartup(String username, String role) throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"%s\", \"password\": \"%s\"}".formatted(username, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value(role));
    }

    @Test
    void noPasswordIsStoredInClearOrLeftUnset() {
        assertThat(jdbc.queryForList("select password_hash from app_user", String.class))
                .hasSize(3)
                .allSatisfy(hash -> assertThat(hash).startsWith("{bcrypt}").doesNotContain(PASSWORD));
    }

    @Test
    void cashierLogsInWithThePinOpensTheRegisterAndSellsADemoArticle() throws Exception {
        String token = JsonPath.read(mockMvc.perform(post("/api/auth/pin-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"caissier\", \"pin\": \"%s\"}".formatted(PIN)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.accessToken");
        String bearer = "Bearer " + token;
        mockMvc.perform(post("/api/cash-sessions").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\", \"openingFloat\": 5000}".formatted(REGISTER)))
                .andExpect(status().isCreated());
        String sale = JsonPath.read(mockMvc.perform(post("/api/sales").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\"}".formatted(REGISTER)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/sales/{id}/lines", sale).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\": \"%s\", \"scan\": \"6130000000015\"}"
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].productName").value("T-shirt coton"))
                .andExpect(jsonPath("$.total").value(1500.00));
        mockMvc.perform(post("/api/sales/{id}/payment", sale).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cashReceived\": 2000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changeGiven").value(500.00));
        mockMvc.perform(get("/api/stock/variants/{id}", BLACK_SHIRT).header("Authorization", bearer))
                .andExpect(jsonPath("$.total").value(11))
                .andExpect(jsonPath("$.stores[0].storeId").value(STORE));
    }

    @Test
    void everyDemoBarcodeIsAnEan13ARealScannerAccepts() {
        assertThat(jdbc.queryForList("select barcode from product_variant", String.class))
                .hasSize(7)
                .allSatisfy(barcode -> {
                    assertThat(barcode).matches("\\d{13}");
                    int sum = 0;
                    for (int position = 0; position < barcode.length(); position++) {
                        sum += (barcode.charAt(position) - '0') * (position % 2 == 0 ? 1 : 3);
                    }
                    assertThat(sum % 10).as("check digit of %s", barcode).isZero();
                });
    }

    @Test
    void everyDemoStockLevelIsExplainedByItsMovements() {
        Integer unexplained = jdbc.queryForObject("""
                select count(*) from stock_level l
                where l.quantity <> (select coalesce(sum(m.quantity), 0) from stock_movement m
                                     where m.variant_id = l.variant_id and m.store_id = l.store_id)
                """, Integer.class);

        assertThat(unexplained).isZero();
        assertThat(jdbc.queryForObject("select count(*) from stock_level", Integer.class)).isPositive();
    }

    @Test
    void everyDemoMovementIsACorrectionWithItsReasonAndTheStockItLeft() {
        Integer wrong = jdbc.queryForObject("""
                select count(*) from stock_movement m
                join stock_level l on l.variant_id = m.variant_id and l.store_id = m.store_id
                where m.type <> 'CORRECTION' or m.reason is null or m.quantity_after <> l.quantity
                """, Integer.class);

        assertThat(wrong).isZero();
    }
}
