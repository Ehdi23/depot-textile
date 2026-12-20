package com.depottextile.catalog.controller;

import static com.depottextile.catalog.controller.CatalogApiTestSupport.cashier;
import static com.depottextile.catalog.controller.CatalogApiTestSupport.manager;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.catalog.ProductPriceChanged;
import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.repository.BrandRepository;
import com.depottextile.catalog.repository.CategoryRepository;
import com.depottextile.catalog.repository.ProductRepository;
import com.depottextile.catalog.repository.ProductVariantRepository;
import com.depottextile.testsupport.ShopFixture;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
class ProductApiIT {

    private static final String T_SHIRT = """
            {"name": "T-shirt coton", "purchasePrice": 800.00, "salePrice": 1500.00, "alertThreshold": 3%s}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository products;

    @Autowired
    private ProductVariantRepository variants;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private BrandRepository brands;

    @Autowired
    private ApplicationEvents events;

    @Test
    void createsProductWithGeneratedReferenceAndSingleVariantWhenNoneIsGiven() throws Exception {
        create(T_SHIRT.formatted(""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value(org.hamcrest.Matchers.matchesPattern("P-\\d{6}")))
                .andExpect(jsonPath("$.name").value("T-shirt coton"))
                .andExpect(jsonPath("$.salePrice").value(1500.00))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.variants.length()").value(1))
                .andExpect(jsonPath("$.variants[0].size").doesNotExist())
                .andExpect(jsonPath("$.variants[0].sku").value(org.hamcrest.Matchers.matchesPattern("P-\\d{6}-01")));
    }

    @Test
    void givesDifferentReferencesToTwoProducts() throws Exception {
        create(T_SHIRT.formatted(""));
        create(T_SHIRT.formatted(""));

        assertThat(products.findAll()).extracting(Product::getReference).doesNotHaveDuplicates().hasSize(2);
    }

    @Test
    void createsProductWithItsReferenceCategoryBrandAndVariants() throws Exception {
        UUID categoryId = categories.saveAndFlush(new Category("T-shirts")).getId();
        UUID brandId = brands.saveAndFlush(new Brand("Atlas")).getId();

        create(T_SHIRT.formatted("""
                , "reference": "TS-001", "categoryId": "%s", "brandId": "%s", "variants": [
                  {"sku": "TS-001-M-BLK", "size": "M", "colour": "Noir", "barcode": "6130000000017"},
                  {"size": "L", "colour": "Noir"}]
                """.formatted(categoryId, brandId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value("TS-001"))
                .andExpect(jsonPath("$.category.name").value("T-shirts"))
                .andExpect(jsonPath("$.brand.name").value("Atlas"))
                .andExpect(jsonPath("$.variants[0].sku").value("TS-001-02"))
                .andExpect(jsonPath("$.variants[1].sku").value("TS-001-M-BLK"))
                .andExpect(jsonPath("$.variants[1].barcode").value("6130000000017"));
    }

    @Test
    void theSameCreationSentTwiceAnswersWithTheFirstProductAndCreatesNothingMore() throws Exception {
        UUID requestId = UUID.randomUUID();
        String body = T_SHIRT.formatted(", \"variants\": [{\"size\": \"M\"}, {\"size\": \"L\"}]");

        String first = createAs(requestId, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String second = createAs(requestId, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertThat(second).isEqualTo(first).contains("\"size\":\"M\"");
        assertThat(products.count()).isEqualTo(1);
        assertThat(variants.count()).isEqualTo(2);
        createAs(UUID.randomUUID(), body).andExpect(status().isCreated());
        assertThat(products.count()).isEqualTo(2);
    }

    @Test
    void aRequestIdSentAgainWithAnotherContentAnswersWithTheFirstProduct() throws Exception {
        UUID requestId = UUID.randomUUID();
        String first = createAs(requestId, T_SHIRT.formatted(", \"reference\": \"TS-001\""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        String second = createAs(requestId, """
                {"name": "Pantalon", "purchasePrice": 1.00, "salePrice": 2.00, "alertThreshold": 0,
                 "reference": "PA-001", "variants": [{"size": "40"}, {"size": "42"}]}
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value("TS-001"))
                .andReturn().getResponse().getContentAsString();

        assertThat(second).isEqualTo(first);
        assertThat(products.findAll()).extracting(Product::getReference).containsExactly("TS-001");
        assertThat(variants.count()).isEqualTo(1);
    }

    @Test
    void refusesACreationWithoutRequestId() throws Exception {
        mockMvc.perform(post("/api/products").with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content(T_SHIRT.formatted("")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.requestId").isNotEmpty());

        assertThat(products.count()).isZero();
    }

    @Test
    void rejectsReferenceAlreadyUsed() throws Exception {
        create(T_SHIRT.formatted(", \"reference\": \"TS-001\""));

        create(T_SHIRT.formatted(", \"reference\": \"TS-001\""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Un produit porte déjà la référence « TS-001 »."));
    }

    @Test
    void rejectsUnknownCategory() throws Exception {
        create(T_SHIRT.formatted(", \"categoryId\": \"%s\"".formatted(UUID.randomUUID())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La catégorie indiquée n'existe pas."));
    }

    @Test
    void rejectsNegativePriceAndMissingName() throws Exception {
        create("{\"purchasePrice\": -1, \"salePrice\": 1500}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.purchasePrice").isNotEmpty())
                .andExpect(jsonPath("$.errors.name").isNotEmpty());
    }

    @Test
    void rejectsTwoVariantsWithSameSizeAndColour() throws Exception {
        create(T_SHIRT.formatted(", \"variants\": [{\"size\": \"M\", \"colour\": \"Noir\"},"
                + " {\"size\": \"m\", \"colour\": \"noir\"}]"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Ce produit a déjà une variante avec cette taille et cette couleur."));
    }

    @Test
    void rejectsTwoVariantsOfOneRequestWithTheSameCombinationHoldingNoSizeOrNoColourAndStoresNothing()
            throws Exception {
        String duplicate = "Ce produit a déjà une variante avec cette taille et cette couleur.";

        create(T_SHIRT.formatted(", \"variants\": [{}, {\"size\": \" \", \"colour\": \"\"}]"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(duplicate));
        create(T_SHIRT.formatted(", \"variants\": [{\"size\": \"M\"}, {\"size\": \"L\"}, {\"size\": \"m \"}]"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(duplicate));
        create(T_SHIRT.formatted(", \"variants\": [{\"colour\": \"Noir\"}, {\"colour\": \"NOIR\"}]"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(duplicate));

        assertThat(products.count()).isZero();
        assertThat(variants.count()).isZero();
    }

    @Test
    void rejectsBarcodeAlreadyUsed() throws Exception {
        create(T_SHIRT.formatted(", \"variants\": [{\"barcode\": \"6130000000017\"}]"));

        create(T_SHIRT.formatted(", \"variants\": [{\"barcode\": \"6130000000017\"}]"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le code-barres « 6130000000017 » est déjà utilisé."));
    }

    @Test
    void cashierCannotReadOrWriteProducts() throws Exception {
        mockMvc.perform(get("/api/products").with(cashier())).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/products").with(cashier()).contentType(MediaType.APPLICATION_JSON)
                        .content(ShopFixture.identified(T_SHIRT.formatted(""))))
                .andExpect(status().isForbidden());
        assertThat(products.count()).isZero();
    }

    @Test
    void listsProductsByPage() throws Exception {
        create(T_SHIRT.formatted(", \"reference\": \"TS-002\""));
        create(T_SHIRT.formatted(", \"reference\": \"TS-001\""));

        mockMvc.perform(get("/api/products?size=1").with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].reference").value("TS-001"))
                .andExpect(jsonPath("$.content[0].variants").doesNotExist())
                .andExpect(jsonPath("$.page.totalElements").value(2));
    }

    @Test
    void readsProductWithItsVariants() throws Exception {
        UUID id = savedTShirt().getId();

        mockMvc.perform(get("/api/products/{id}", id).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value("TS-010"))
                .andExpect(jsonPath("$.purchasePrice").value(800.00))
                .andExpect(jsonPath("$.variants[0].sku").value("TS-010-M"));
        mockMvc.perform(get("/api/products/{id}", UUID.randomUUID()).with(manager()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Produit introuvable."));
    }

    @Test
    void updatesProductAndAnnouncesPriceChange() throws Exception {
        UUID id = savedTShirt().getId();

        mockMvc.perform(put("/api/products/{id}", id).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "T-shirt bio", "purchasePrice": 800.00, "salePrice": 1700.00,
                                 "alertThreshold": 5, "active": false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("T-shirt bio"))
                .andExpect(jsonPath("$.salePrice").value(1700.00))
                .andExpect(jsonPath("$.alertThreshold").value(5))
                .andExpect(jsonPath("$.active").value(false));

        assertThat(events.stream(ProductPriceChanged.class)).singleElement().satisfies(event -> {
            assertThat(event.productId()).isEqualTo(id);
            assertThat(event.oldSalePrice()).isEqualByComparingTo("1500.00");
            assertThat(event.newSalePrice()).isEqualByComparingTo("1700.00");
        });
    }

    @Test
    void announcesNothingWhenPricesAreUnchanged() throws Exception {
        UUID id = savedTShirt().getId();

        mockMvc.perform(put("/api/products/{id}", id).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "T-shirt bio", "purchasePrice": 800, "salePrice": 1500.0,
                                 "alertThreshold": 3, "active": true}
                                """))
                .andExpect(status().isOk());

        assertThat(events.stream(ProductPriceChanged.class)).isEmpty();
    }

    @Test
    void addsVariantToProduct() throws Exception {
        UUID id = savedTShirt().getId();

        mockMvc.perform(post("/api/products/{id}/variants", id).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"size\": \"L\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.sku").value("TS-010-02"))
                .andExpect(jsonPath("$.size").value("L"));
        mockMvc.perform(post("/api/products/{id}/variants", id).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"size\": \"L\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/products/{id}/variants", id).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"sku\": \"TS-010-M\", \"size\": \"XL\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La référence de variante « TS-010-M » est déjà utilisée."));
    }

    @Test
    void refusesToAddAVariantToAnUnknownProduct() throws Exception {
        mockMvc.perform(post("/api/products/{id}/variants", UUID.randomUUID()).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"size\": \"L\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Produit introuvable."));

        assertThat(variants.count()).isZero();
    }

    @Test
    void changesBarcodeAndActivityOfVariant() throws Exception {
        Product product = savedTShirt();
        UUID variantId = product.getVariants().get(0).getId();

        mockMvc.perform(put("/api/products/{id}/variants/{variantId}", product.getId(), variantId).with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\": \"M\", \"barcode\": \"6130000000994\", \"active\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value("M"))
                .andExpect(jsonPath("$.barcode").value("6130000000994"))
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(put("/api/products/{id}/variants/{variantId}", product.getId(), UUID.randomUUID())
                        .with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"barcode\": null, \"active\": true}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Variante introuvable."));
    }

    @Test
    void refusesToGiveVariantTheBarcodeOfAnother() throws Exception {
        Product product = savedTShirt();
        create(T_SHIRT.formatted(", \"variants\": [{\"barcode\": \"6130000000017\"}]"));
        UUID variantId = product.getVariants().get(0).getId();

        mockMvc.perform(put("/api/products/{id}/variants/{variantId}", product.getId(), variantId).with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\": \"M\", \"barcode\": \"6130000000017\", \"active\": true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le code-barres « 6130000000017 » est déjà utilisé."));

        assertThat(product.getVariants().get(0).getBarcode()).isEqualTo("6130000000109");
    }

    @Test
    void cashierCannotChangeProductsOrVariants() throws Exception {
        Product product = savedTShirt();
        UUID variantId = product.getVariants().get(0).getId();

        mockMvc.perform(put("/api/products/{id}", product.getId()).with(cashier())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "T-shirt bio", "purchasePrice": 800.00, "salePrice": 1.00,
                                 "alertThreshold": 5, "active": true}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/products/{id}/variants", product.getId()).with(cashier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"size\": \"L\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/products/{id}/variants/{variantId}", product.getId(), variantId).with(cashier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"barcode\": null, \"active\": false}"))
                .andExpect(status().isForbidden());

        assertThat(product.getSalePrice()).isEqualByComparingTo("1500.00");
        assertThat(product.getVariants()).singleElement().satisfies(variant -> {
            assertThat(variant.getBarcode()).isEqualTo("6130000000109");
            assertThat(variant.isActive()).isTrue();
        });
        assertThat(events.stream(ProductPriceChanged.class)).isEmpty();
    }

    @Test
    void keepsTheDescriptionAndTheAlertThresholdGivenAtCreation() throws Exception {
        create(T_SHIRT.formatted(", \"description\": \" Col rond, manches courtes \""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Col rond, manches courtes"))
                .andExpect(jsonPath("$.alertThreshold").value(3));

        assertThat(products.findAll()).singleElement().satisfies(product -> {
            assertThat(product.getDescription()).isEqualTo("Col rond, manches courtes");
            assertThat(product.getAlertThreshold()).isEqualTo(3);
        });
    }

    @Test
    void updatesDescriptionCategoryBrandAndPurchasePriceOfProduct() throws Exception {
        Product product = savedTShirt();
        UUID categoryId = categories.saveAndFlush(new Category("T-shirts")).getId();
        UUID brandId = brands.saveAndFlush(new Brand("Atlas")).getId();

        mockMvc.perform(put("/api/products/{id}", product.getId()).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "T-shirt coton", "description": "Col rond", "categoryId": "%s",
                                 "brandId": "%s", "purchasePrice": 950.00, "salePrice": 1500.00,
                                 "alertThreshold": 3, "active": true}
                                """.formatted(categoryId, brandId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Col rond"))
                .andExpect(jsonPath("$.category.id").value(categoryId.toString()))
                .andExpect(jsonPath("$.brand.id").value(brandId.toString()))
                .andExpect(jsonPath("$.purchasePrice").value(950.00));

        assertThat(product.getDescription()).isEqualTo("Col rond");
        assertThat(product.getCategory().getId()).isEqualTo(categoryId);
        assertThat(product.getBrand().getId()).isEqualTo(brandId);
        assertThat(product.getPurchasePrice()).isEqualByComparingTo("950.00");
    }

    private ResultActions create(String body) throws Exception {
        return createAs(UUID.randomUUID(), body);
    }

    private ResultActions createAs(UUID requestId, String body) throws Exception {
        String identified = body.replaceFirst("\\{", "{\"requestId\": \"%s\", ".formatted(requestId));
        return mockMvc.perform(post("/api/products").with(manager())
                .contentType(MediaType.APPLICATION_JSON).content(identified));
    }

    private Product savedTShirt() {
        Product product = new Product("TS-010", "T-shirt coton", new BigDecimal("800.00"), new BigDecimal("1500.00"));
        product.setAlertThreshold(3);
        product.addVariant("TS-010-M", "M", null).setBarcode("6130000000109");
        return products.saveAndFlush(product);
    }
}
