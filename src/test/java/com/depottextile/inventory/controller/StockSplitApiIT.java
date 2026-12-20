package com.depottextile.inventory.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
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
class StockSplitApiIT {

    private static final String RED_M = "{\"size\": \"M\", \"colour\": \"Rouge\", \"quantity\": 12}";
    private static final String BLUE = "{\"size\": null, \"colour\": \"Bleu\", \"quantity\": 10}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private ShopFixture shop;
    private UUID algiers;
    private UUID oran;
    private UUID product;
    private UUID lot;

    @BeforeEach
    void receiveALot() throws Exception {
        shop = new ShopFixture(mockMvc);
        algiers = shop.store("ALG1");
        oran = shop.store("ORN1");
        String created = mockMvc.perform(post("/api/products").with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(ShopFixture.identified("""
                                {"reference": "LOT-1", "name": "Lot de chemises", "purchasePrice": 100.00,
                                 "salePrice": 900.00, "alertThreshold": 0}
                                """)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        product = UUID.fromString(JsonPath.read(created, "$.id"));
        lot = UUID.fromString(JsonPath.read(created, "$.variants[0].id"));
        shop.stock(lot, algiers, 36);
        shop.stock(lot, oran, 5);
    }

    @Test
    void movesThePiecesOfALotToNewVariantsAndRecordsEveryMovement() throws Exception {
        String answer = split(UUID.randomUUID(), algiers, lot, RED_M, BLUE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.variantId").value(lot.toString()))
                .andExpect(jsonPath("$.storeId").value(algiers.toString()))
                .andExpect(jsonPath("$.remaining").value(14))
                .andExpect(jsonPath("$.parts.length()").value(2))
                .andExpect(jsonPath("$.parts[0].size").value("M"))
                .andExpect(jsonPath("$.parts[0].colour").value("Rouge"))
                .andExpect(jsonPath("$.parts[0].quantity").value(12))
                .andExpect(jsonPath("$.parts[0].quantityAfter").value(12))
                .andExpect(jsonPath("$.parts[1].size").doesNotExist())
                .andExpect(jsonPath("$.parts[1].colour").value("Bleu"))
                .andExpect(jsonPath("$.parts[1].quantity").value(10))
                .andExpect(jsonPath("$.parts[1].quantityAfter").value(10))
                .andReturn().getResponse().getContentAsString();
        String splitId = JsonPath.read(answer, "$.id");
        String red = JsonPath.read(answer, "$.parts[0].variantId");
        String blue = JsonPath.read(answer, "$.parts[1].variantId");

        mockMvc.perform(get("/api/products/{id}", product).with(role("MANAGER")))
                .andExpect(jsonPath("$.variants.length()").value(3))
                .andExpect(jsonPath("$.variants[?(@.id == '%s')].size".formatted(red), contains("M")))
                .andExpect(jsonPath("$.variants[?(@.id == '%s')].colour".formatted(red), contains("Rouge")))
                .andExpect(jsonPath("$.variants[?(@.id == '%s')].active".formatted(red), contains(true)))
                .andExpect(jsonPath("$.variants[?(@.id == '%s')].sku".formatted(red),
                        contains(matchesPattern("LOT-1-\\d{2}"))))
                .andExpect(jsonPath("$.variants[?(@.id == '%s')].colour".formatted(blue), contains("Bleu")));
        assertThat(read("select count(*) from product_variant where product_id = ? "
                + "and barcode is null and active = true", Integer.class, product)).isEqualTo(3);
        assertThat(stock(lot, algiers)).isEqualTo(14);
        assertThat(stock(UUID.fromString(red), algiers)).isEqualTo(12);
        assertThat(stock(UUID.fromString(blue), algiers)).isEqualTo(10);
        assertThat(stock(lot, oran)).isEqualTo(5);
        mockMvc.perform(get("/api/stock/movements").param("storeId", algiers.toString())
                        .param("sort", "quantity,asc").with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(4))
                .andExpect(jsonPath("$.content[0].variantId").value(lot.toString()))
                .andExpect(jsonPath("$.content[0].type").value("SPLIT"))
                .andExpect(jsonPath("$.content[0].quantity").value(-22))
                .andExpect(jsonPath("$.content[0].quantityAfter").value(14))
                .andExpect(jsonPath("$.content[0].documentType").value("STOCK_SPLIT"))
                .andExpect(jsonPath("$.content[0].documentId").value(splitId))
                .andExpect(jsonPath("$.content[0].userId").value(ShopFixture.USER_ID.toString()))
                .andExpect(jsonPath("$.content[1].variantId").value(blue))
                .andExpect(jsonPath("$.content[1].type").value("SPLIT"))
                .andExpect(jsonPath("$.content[1].quantity").value(10))
                .andExpect(jsonPath("$.content[1].quantityAfter").value(10))
                .andExpect(jsonPath("$.content[1].documentId").value(splitId))
                .andExpect(jsonPath("$.content[2].variantId").value(red))
                .andExpect(jsonPath("$.content[2].quantity").value(12))
                .andExpect(jsonPath("$.content[2].documentType").value("STOCK_SPLIT"))
                .andExpect(jsonPath("$.content[2].documentId").value(splitId));
    }

    @Test
    void addsToTheStockOfAVariantThatAlreadyHasThisSizeAndColourWhateverTheCase() throws Exception {
        UUID red = addVariant("M", "Rouge");
        shop.stock(red, algiers, 3);

        split(UUID.randomUUID(), algiers, lot, "{\"size\": \" m \", \"colour\": \"ROUGE\", \"quantity\": 12}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remaining").value(24))
                .andExpect(jsonPath("$.parts[0].variantId").value(red.toString()))
                .andExpect(jsonPath("$.parts[0].size").value("M"))
                .andExpect(jsonPath("$.parts[0].colour").value("Rouge"))
                .andExpect(jsonPath("$.parts[0].quantityAfter").value(15));

        assertThat(variantCount()).isEqualTo(2);
        assertThat(stock(red, algiers)).isEqualTo(15);
    }

    @Test
    void anInactiveVariantReceivesThePiecesAndStaysInactive() throws Exception {
        UUID red = addVariant("M", "Rouge");
        mockMvc.perform(put("/api/products/{id}/variants/{variantId}", product, red).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\": \"M\", \"colour\": \"Rouge\", \"active\": false}"))
                .andExpect(status().isOk());

        split(UUID.randomUUID(), algiers, lot, RED_M).andExpect(status().isCreated())
                .andExpect(jsonPath("$.parts[0].variantId").value(red.toString()));

        assertThat(stock(red, algiers)).isEqualTo(12);
        assertThat(read("select active from product_variant where id = ?", Boolean.class, red))
                .isFalse();
    }

    @Test
    void aLotSplitToItsLastPieceStaysActive() throws Exception {
        split(UUID.randomUUID(), algiers, lot, RED_M, "{\"colour\": \"Bleu\", \"quantity\": 24}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remaining").value(0));

        assertThat(stock(lot, algiers)).isZero();
        assertThat(read("select active from product_variant where id = ?", Boolean.class, lot))
                .isTrue();
    }

    @Test
    void refusesARequestWithoutPartOrWithAQuantityBelowOne() throws Exception {
        split(UUID.randomUUID(), algiers, lot).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.parts").isNotEmpty());
        send("{\"requestId\": \"%s\", \"storeId\": \"%s\", \"variantId\": \"%s\"}"
                .formatted(UUID.randomUUID(), algiers, lot))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.parts").isNotEmpty());
        split(UUID.randomUUID(), algiers, lot, "{\"size\": \"M\", \"quantity\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['parts[0].quantity']").isNotEmpty());
        split(UUID.randomUUID(), algiers, lot, RED_M, "{\"size\": \"L\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['parts[1].quantity']").isNotEmpty());
        split(null, algiers, lot, RED_M).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.requestId").isNotEmpty());
        split(UUID.randomUUID(), algiers, lot, "{\"size\": \"M\", \"quantity\": 1}")
                .andExpect(status().isCreated());
    }

    @Test
    void refusesAPartWithoutSizeAndColour() throws Exception {
        split(UUID.randomUUID(), algiers, lot, RED_M, "{\"size\": \"  \", \"colour\": \"\", \"quantity\": 2}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Chaque part doit avoir une taille ou une couleur."));
        split(UUID.randomUUID(), algiers, lot, "{\"quantity\": 2}")
                .andExpect(status().isBadRequest());

        expectNothingMoved();
    }

    @Test
    void refusesTheSameSizeAndColourTwiceInOneRequest() throws Exception {
        split(UUID.randomUUID(), algiers, lot, RED_M, BLUE,
                "{\"size\": \"m\", \"colour\": \" rouge\", \"quantity\": 1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La même taille et la même couleur figurent deux fois."));
        split(UUID.randomUUID(), algiers, lot, BLUE, "{\"colour\": \"BLEU\", \"quantity\": 1}")
                .andExpect(status().isBadRequest());

        expectNothingMoved();
    }

    @Test
    void refusesAPartThatIsTheLotItself() throws Exception {
        UUID red = addVariant("M", "Rouge");
        shop.stock(red, algiers, 8);

        split(UUID.randomUUID(), algiers, red, BLUE, "{\"size\": \"m\", \"colour\": \"ROUGE \", \"quantity\": 1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Une part ne peut pas être l'article réparti lui-même."));

        assertThat(stock(red, algiers)).isEqualTo(8);
        assertThat(variantCount()).isEqualTo(2);
        split(UUID.randomUUID(), algiers, red, "{\"size\": \"M\", \"colour\": \"Bleu\", \"quantity\": 1}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remaining").value(7));
    }

    @Test
    void refusesAnUnknownLotOrStore() throws Exception {
        split(UUID.randomUUID(), UUID.randomUUID(), lot, RED_M).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La boutique indiquée n'existe pas."));
        split(UUID.randomUUID(), algiers, UUID.randomUUID(), RED_M).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("L'article indiqué n'existe pas."));

        expectNothingMoved();
    }

    @Test
    void theSameRequestSentTwiceAnswersWithTheFirstSplitAndMovesNothingMore() throws Exception {
        UUID requestId = UUID.randomUUID();
        String first = split(requestId, algiers, lot, RED_M, BLUE).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        shop.stock(lot, algiers, 20);

        String second = split(requestId, algiers, lot, RED_M, BLUE).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertThat(second).isEqualTo(first).contains("\"remaining\":14");
        assertThat(stock(lot, algiers)).isEqualTo(20);
        assertThat(variantCount()).isEqualTo(3);
        assertThat(read("select count(*) from stock_split", Integer.class)).isEqualTo(1);
        assertThat(read("select count(*) from stock_movement where type = 'SPLIT'", Integer.class))
                .isEqualTo(3);
    }

    @Test
    void aRequestIdThatServedForAnotherLotOrStoreIsRefused() throws Exception {
        UUID requestId = UUID.randomUUID();
        split(requestId, algiers, lot, RED_M).andExpect(status().isCreated());
        UUID red = addVariant("L", "Rouge");
        shop.stock(red, algiers, 4);

        split(requestId, oran, lot, RED_M).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette demande a déjà servi pour une autre répartition."));
        split(requestId, algiers, red, BLUE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette demande a déjà servi pour une autre répartition."));

        assertThat(stock(lot, oran)).isEqualTo(5);
        assertThat(stock(red, algiers)).isEqualTo(4);
        assertThat(read("select count(*) from stock_split", Integer.class)).isEqualTo(1);
    }

    @Test
    void needsAManager() throws Exception {
        String body = body(UUID.randomUUID(), algiers, lot, RED_M);

        mockMvc.perform(post("/api/stock/splits").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/stock/splits").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        expectNothingMoved();
    }

    private void expectNothingMoved() {
        assertThat(stock(lot, algiers)).isEqualTo(36);
        assertThat(stock(lot, oran)).isEqualTo(5);
        assertThat(variantCount()).isEqualTo(1);
        assertThat(read("select count(*) from stock_movement", Integer.class)).isEqualTo(2);
        assertThat(read("select count(*) from stock_level", Integer.class)).isEqualTo(2);
        assertThat(read("select count(*) from stock_split", Integer.class)).isZero();
        assertThat(read("select count(*) from stock_split_part", Integer.class)).isZero();
    }

    private int stock(UUID variantId, UUID storeId) {
        entityManager.flush();
        List<Integer> quantity = jdbc.queryForList(
                "select quantity from stock_level where variant_id = ? and store_id = ?", Integer.class,
                variantId, storeId);
        return quantity.isEmpty() ? 0 : quantity.get(0);
    }

    private <T> T read(String sql, Class<T> type, Object... arguments) {
        entityManager.flush();
        return jdbc.queryForObject(sql, type, arguments);
    }

    private int variantCount() {
        return read("select count(*) from product_variant where product_id = ?", Integer.class,
                product);
    }

    private UUID addVariant(String size, String colour) throws Exception {
        String created = mockMvc.perform(post("/api/products/{id}/variants", product).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\": \"%s\", \"colour\": \"%s\"}".formatted(size, colour)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(created, "$.id"));
    }

    private ResultActions split(UUID requestId, UUID storeId, UUID variantId, String... parts) throws Exception {
        return send(body(requestId, storeId, variantId, parts));
    }

    private ResultActions send(String body) throws Exception {
        return mockMvc.perform(post("/api/stock/splits").with(role("MANAGER"))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String body(UUID requestId, UUID storeId, UUID variantId, String... parts) {
        String request = requestId == null ? "null" : "\"" + requestId + "\"";
        return "{\"requestId\": %s, \"storeId\": \"%s\", \"variantId\": \"%s\", \"parts\": [%s]}"
                .formatted(request, storeId, variantId, String.join(",", parts));
    }
}
