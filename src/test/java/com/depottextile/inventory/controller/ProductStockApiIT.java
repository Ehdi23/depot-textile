package com.depottextile.inventory.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ProductStockApiIT {

    private static final List<String> SHIRT_SKUS = List.of("CH-S", "CH-M", "CH-L");

    @Autowired
    private MockMvc mockMvc;

    private ShopFixture shop;
    private UUID algiers;
    private UUID oran;
    private UUID shirt;
    private List<UUID> shirtVariants;

    @BeforeEach
    void openShop() throws Exception {
        shop = new ShopFixture(mockMvc);
        algiers = shop.store("ALG1");
        oran = shop.store("ORN1");
        String created = product("Chemise", SHIRT_SKUS.toArray(String[]::new));
        shirt = UUID.fromString(JsonPath.read(created, "$.id"));
        shirtVariants = SHIRT_SKUS.stream()
                .map(sku -> UUID.fromString(JsonPath.<List<String>>read(
                        created, "$.variants[?(@.sku == '%s')].id".formatted(sku)).get(0)))
                .toList();
    }

    @Test
    void totalIsTheSumAndLowestTheSmallestStockOfTheVariantsInTheStore() throws Exception {
        shop.stock(shirtVariants.get(0), algiers, 7);
        shop.stock(shirtVariants.get(1), algiers, 2);
        shop.stock(shirtVariants.get(2), algiers, 5);

        stockOf(algiers, shirt)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productId").value(shirt.toString()))
                .andExpect(jsonPath("$[0].total").value(14))
                .andExpect(jsonPath("$[0].lowest").value(2));
    }

    @Test
    void aVariantWithoutStockRowCountsAsZero() throws Exception {
        shop.stock(shirtVariants.get(0), algiers, 7);
        shop.stock(shirtVariants.get(1), algiers, 2);

        stockOf(algiers, shirt)
                .andExpect(jsonPath("$[0].total").value(9))
                .andExpect(jsonPath("$[0].lowest").value(0));
    }

    @Test
    void anInactiveVariantIsIgnored() throws Exception {
        shop.stock(shirtVariants.get(0), algiers, 7);
        shop.stock(shirtVariants.get(1), algiers, 2);
        shop.stock(shirtVariants.get(2), algiers, 5);
        deactivateShirt(1);

        stockOf(algiers, shirt)
                .andExpect(jsonPath("$[0].total").value(12))
                .andExpect(jsonPath("$[0].lowest").value(5));
    }

    @Test
    void theStockOfAnotherStoreIsNotCounted() throws Exception {
        shop.stock(shirtVariants.get(0), algiers, 7);
        shop.stock(shirtVariants.get(1), algiers, 2);
        shop.stock(shirtVariants.get(2), algiers, 5);
        shop.stock(shirtVariants.get(1), oran, 40);
        shop.stock(shirtVariants.get(2), oran, 1);

        stockOf(algiers, shirt)
                .andExpect(jsonPath("$[0].total").value(14))
                .andExpect(jsonPath("$[0].lowest").value(2));
        stockOf(oran, shirt)
                .andExpect(jsonPath("$[0].total").value(41))
                .andExpect(jsonPath("$[0].lowest").value(0));
    }

    @Test
    void aProductWithoutActiveVariantHasNoStock() throws Exception {
        for (int variant = 0; variant < shirtVariants.size(); variant++) {
            shop.stock(shirtVariants.get(variant), algiers, 4);
            deactivateShirt(variant);
        }

        stockOf(algiers, shirt)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productId").value(shirt.toString()))
                .andExpect(jsonPath("$[0].total").value(0))
                .andExpect(jsonPath("$[0].lowest").value(0));
    }

    @Test
    void answersOneEntryPerKnownProductAndLeavesUnknownOnesOut() throws Exception {
        String created = product("Veste", "VE-U");
        UUID jacket = UUID.fromString(JsonPath.read(created, "$.id"));
        UUID jacketVariant = UUID.fromString(JsonPath.read(created, "$.variants[0].id"));
        shop.stock(shirtVariants.get(0), algiers, 7);
        shop.stock(jacketVariant, algiers, 3);

        stockOf(algiers, jacket, UUID.randomUUID(), shirt, jacket)
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].productId", contains(jacket.toString(), shirt.toString())))
                .andExpect(jsonPath("$[0].total").value(3))
                .andExpect(jsonPath("$[0].lowest").value(3))
                .andExpect(jsonPath("$[1].total").value(7))
                .andExpect(jsonPath("$[1].lowest").value(0));
        stockOf(algiers, UUID.randomUUID()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void anUnknownStoreHasNoStockLikeTheListOfItsLevels() throws Exception {
        shop.stock(shirtVariants.get(0), algiers, 7);

        stockOf(UUID.randomUUID(), shirt)
                .andExpect(jsonPath("$[0].productId").value(shirt.toString()))
                .andExpect(jsonPath("$[0].total").value(0))
                .andExpect(jsonPath("$[0].lowest").value(0));
    }

    @Test
    void acceptsTwoHundredProductsAndRefusesOneMore() throws Exception {
        mockMvc.perform(get("/api/stock/stores/{id}/products", algiers).with(role("CASHIER"))
                        .param("productIds", identifiers(199) + "," + shirt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/stock/stores/{id}/products", algiers).with(role("CASHIER"))
                        .param("productIds", identifiers(200) + "," + shirt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Trop de produits demandés : 200 au plus par demande."));
    }

    @Test
    void refusesARequestWithoutProducts() throws Exception {
        mockMvc.perform(get("/api/stock/stores/{id}/products", algiers).with(role("CASHIER"))
                        .param("productIds", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Indiquez au moins un produit."));
        mockMvc.perform(get("/api/stock/stores/{id}/products", algiers).with(role("CASHIER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le paramètre « productIds » est obligatoire."));
        mockMvc.perform(get("/api/stock/stores/{id}/products", algiers).with(role("CASHIER"))
                        .param("productIds", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void needsATokenAndAcceptsACashier() throws Exception {
        mockMvc.perform(get("/api/stock/stores/{id}/products", algiers).param("productIds", shirt.toString()))
                .andExpect(status().isUnauthorized());
        stockOf(algiers, shirt).andExpect(jsonPath("$.length()").value(1));
    }

    private ResultActions stockOf(UUID storeId, UUID... productIds) throws Exception {
        String joined = Stream.of(productIds).map(UUID::toString).collect(Collectors.joining(","));
        return mockMvc.perform(get("/api/stock/stores/{id}/products", storeId).with(role("CASHIER"))
                        .param("productIds", joined))
                .andExpect(status().isOk());
    }

    private static String identifiers(int count) {
        return Stream.generate(UUID::randomUUID).limit(count).map(UUID::toString).collect(Collectors.joining(","));
    }

    private String product(String name, String... skus) throws Exception {
        String variants = Stream.of(skus)
                .map(sku -> "{\"sku\": \"%s\", \"size\": \"%s\"}".formatted(sku, sku))
                .collect(Collectors.joining(","));
        return mockMvc.perform(post("/api/products").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(ShopFixture.identified("""
                                {"name": "%s", "purchasePrice": 100.00, "salePrice": 900.00, "alertThreshold": 2,
                                 "variants": [%s]}
                                """.formatted(name, variants))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private void deactivateShirt(int variant) throws Exception {
        mockMvc.perform(put("/api/products/{id}/variants/{variantId}", shirt, shirtVariants.get(variant))
                        .with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\": \"%s\", \"active\": false}".formatted(SHIRT_SKUS.get(variant))))
                .andExpect(status().isOk());
    }
}
