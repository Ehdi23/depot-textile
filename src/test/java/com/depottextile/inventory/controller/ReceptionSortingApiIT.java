package com.depottextile.inventory.controller;

import static com.depottextile.inventory.controller.ReceptionCalls.CASHIER;
import static com.depottextile.inventory.controller.ReceptionCalls.MANAGER;
import static com.depottextile.inventory.controller.ReceptionCalls.invoiceLine;
import static com.depottextile.inventory.controller.ReceptionCalls.knownProduct;
import static com.depottextile.inventory.controller.ReceptionCalls.newArticle;
import static com.depottextile.inventory.controller.ReceptionCalls.sortingBody;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ReceptionSortingApiIT {

    private static final String NOT_DRAFT =
            "Cette réception n'est plus un brouillon : elle ne peut plus être modifiée.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private ShopFixture shop;
    private ReceptionCalls calls;
    private UUID algiers;
    private UUID zara;
    private UUID mango;
    private UUID shirts;
    private UUID trousers;
    private UUID jean;
    private UUID jeanXl;
    private UUID reception;
    private UUID line;

    @BeforeEach
    void receiveAnInvoicedLine() throws Exception {
        shop = new ShopFixture(mockMvc);
        calls = new ReceptionCalls(mockMvc);
        algiers = shop.store("ALG1");
        zara = calls.brand("Zara");
        mango = calls.brand("Mango");
        shirts = calls.category("Chemises");
        trousers = calls.category("Pantalons");
        String created = calls.send("ADMIN", post("/api/products"), """
                        {"requestId": "%s", "reference": "JEAN-1", "name": "Jean", "purchasePrice": 100.00,
                         "salePrice": 900.00,
                         "alertThreshold": 2, "variants": [{"size": "XL", "colour": "Noir"}]}
                        """.formatted(UUID.randomUUID())).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        jean = UUID.fromString(JsonPath.read(created, "$.id"));
        jeanXl = UUID.fromString(JsonPath.read(created, "$.variants[0].id"));
        shop.stock(jeanXl, algiers, 3);
        reception = calls.created(algiers, "Arrivage");
        line = calls.lineId(calls.invoice(MANAGER, reception, invoiceLine("T-SHIRTS", zara, null, 24, "850.00")), 0);
    }

    @Test
    void aManagerSortsALineIntoNewArticlesAndKnownProducts() throws Exception {
        String known = "{\"productId\": \"%s\", \"productName\": \"Ignoré\", \"size\": \" XL \", \"colour\": \"Noir\", "
                .formatted(jean) + "\"purchasePrice\": 1.00, \"salePrice\": 2.00, \"quantity\": 6}";
        String priced = "{\"productName\": \" Polo \", \"size\": \"L\", \"purchasePrice\": 900.0, "
                + "\"salePrice\": 2000.00, \"quantity\": 6}";

        String answer = calls.sorting(MANAGER, reception, line,
                        sortingBody(shirts, 22, newArticle("Polo", "M", "Bleu", "2000.0", 10), known, priced))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.lines[0].category.id").value(shirts.toString()))
                .andExpect(jsonPath("$.lines[0].category.name").value("Chemises"))
                .andExpect(jsonPath("$.lines[0].countedQuantity").value(22))
                .andExpect(jsonPath("$.lines[0].quantities.announced").value(24))
                .andExpect(jsonPath("$.lines[0].quantities.real").value(22))
                .andExpect(jsonPath("$.lines[0].quantities.gap").value(-2))
                .andExpect(jsonPath("$.lines[0].quantities.sorted").value(22))
                .andExpect(jsonPath("$.lines[0].parts.length()").value(3))
                .andExpect(jsonPath("$.lines[0].parts[0].id").isNotEmpty())
                .andExpect(jsonPath("$.lines[0].parts[0].productId").doesNotExist())
                .andExpect(jsonPath("$.lines[0].parts[0].productName").value("Polo"))
                .andExpect(jsonPath("$.lines[0].parts[0].size").value("M"))
                .andExpect(jsonPath("$.lines[0].parts[0].colour").value("Bleu"))
                .andExpect(jsonPath("$.lines[0].parts[0].purchasePrice").value(850.00))
                .andExpect(jsonPath("$.lines[0].parts[0].salePrice").value(2000.00))
                .andExpect(jsonPath("$.lines[0].parts[0].quantity").value(10))
                .andExpect(jsonPath("$.lines[0].parts[1].productId").value(jean.toString()))
                .andExpect(jsonPath("$.lines[0].parts[1].productName").value("Jean"))
                .andExpect(jsonPath("$.lines[0].parts[1].size").value("XL"))
                .andExpect(jsonPath("$.lines[0].parts[1].colour").value("Noir"))
                .andExpect(jsonPath("$.lines[0].parts[1].purchasePrice").doesNotExist())
                .andExpect(jsonPath("$.lines[0].parts[1].salePrice").doesNotExist())
                .andExpect(jsonPath("$.lines[0].parts[1].quantity").value(6))
                .andExpect(jsonPath("$.lines[0].parts[2].productName").value("Polo"))
                .andExpect(jsonPath("$.lines[0].parts[2].colour").doesNotExist())
                .andExpect(jsonPath("$.lines[0].parts[2].purchasePrice").value(900.00))
                .andReturn().getResponse().getContentAsString();

        assertThat(answer).contains("\"salePrice\":2000.00").contains("\"purchasePrice\":900.00");
        assertThat(count("product")).isEqualTo(1);
        assertThat(count("stock_movement where type = 'RECEPTION'")).isZero();
        assertThat(stock(jeanXl)).isEqualTo(3);
    }

    @Test
    void aSecondSortingReplacesTheFirstEntirely() throws Exception {
        calls.sorting(MANAGER, reception, line, sortingBody(shirts, 22,
                newArticle("Polo", "M", "Bleu", "2000.00", 10), newArticle("Polo", "L", "Bleu", "2000.00", 12)))
                .andExpect(status().isOk());

        calls.sort(reception, line, null, newArticle("Chemise", null, null, "1800.00", 24))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].category").doesNotExist())
                .andExpect(jsonPath("$.lines[0].countedQuantity").doesNotExist())
                .andExpect(jsonPath("$.lines[0].quantities.real").value(24))
                .andExpect(jsonPath("$.lines[0].quantities.gap").value(0))
                .andExpect(jsonPath("$.lines[0].quantities.sorted").value(24))
                .andExpect(jsonPath("$.lines[0].parts.length()").value(1))
                .andExpect(jsonPath("$.lines[0].parts[0].productName").value("Chemise"))
                .andExpect(jsonPath("$.lines[0].parts[0].size").doesNotExist());
        assertThat(count("reception_part")).isEqualTo(1);

        calls.sort(reception, line, 0).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].countedQuantity").value(0))
                .andExpect(jsonPath("$.lines[0].quantities.real").value(0))
                .andExpect(jsonPath("$.lines[0].quantities.gap").value(-24))
                .andExpect(jsonPath("$.lines[0].parts").value(empty()));
        assertThat(count("reception_part")).isZero();
    }

    @Test
    void refusesAPartThatNamesNoArticleHasNoSalePriceOrIsOutOfBounds() throws Exception {
        String nameless = "Chaque part désigne un produit existant ou porte le nom du nouvel article.";
        String priceless = "Un nouvel article doit avoir un prix de vente.";
        calls.sort(reception, line, null, "{\"size\": \"M\", \"salePrice\": 2000.00, \"quantity\": 1}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(nameless));
        calls.sort(reception, line, null, newArticle("   ", "M", null, "2000.00", 1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(nameless));
        calls.sort(reception, line, null, newArticle("Polo", "M", null, "null", 1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(priceless));
        expectInvalid(calls.sort(reception, line, null, newArticle("Polo", "M", null, "0", 1)),
                "parts[0].salePrice");
        expectInvalid(calls.sort(reception, line, null, newArticle("Polo", "M", null, "20.005", 1)),
                "parts[0].salePrice");
        expectInvalid(calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 0)),
                "parts[0].quantity");
        expectInvalid(calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 1_000_001)),
                "parts[0].quantity");
        expectInvalid(calls.sort(reception, line, null, "{\"productName\": \"Polo\", \"salePrice\": 2000.00}"),
                "parts[0].quantity");
        expectInvalid(calls.sort(reception, line, null,
                "{\"productName\": \"Polo\", \"salePrice\": 2000.00, \"purchasePrice\": -1, \"quantity\": 1}"),
                "parts[0].purchasePrice");
        expectInvalid(calls.sort(reception, line, null, newArticle("x".repeat(201), "M", null, "2000.00", 1)),
                "parts[0].productName");
        expectInvalid(calls.sort(reception, line, null, newArticle("Polo", "x".repeat(31), null, "2000.00", 1)),
                "parts[0].size");
        expectInvalid(calls.sort(reception, line, null, newArticle("Polo", "M", "x".repeat(51), "2000.00", 1)),
                "parts[0].colour");
        expectInvalid(calls.sort(reception, line, -1), "countedQuantity");
        expectInvalid(calls.sort(reception, line, 1_000_001), "countedQuantity");
        String[] tooMany = new String[101];
        Arrays.setAll(tooMany, index -> newArticle("Polo " + index, "M", null, "2000.00", 1));
        expectInvalid(calls.sort(reception, line, 1_000_000, tooMany), "parts");
        expectInvalid(calls.sorting(MANAGER, reception, line, "{}"), "parts");
        assertThat(count("reception_part")).isZero();

        calls.sort(reception, line, 1_000_000,
                        newArticle("x".repeat(200), "x".repeat(30), "x".repeat(50), "0.01", 1_000_000))
                .andExpect(status().isOk());
    }

    @Test
    void refusesAPartOfAnUnknownOrDeactivatedProductAndAnUnknownCategory() throws Exception {
        calls.sort(reception, line, null, knownProduct(UUID.randomUUID(), "M", null, 1))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("Le produit indiqué n'existe pas."));
        calls.sorting(MANAGER, reception, line, sortingBody(UUID.randomUUID(), null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La catégorie indiquée n'existe pas."));
        deactivateJean();
        calls.sort(reception, line, null, knownProduct(jean, "M", null, 1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le produit « Jean » est désactivé : réactivez-le avant "
                        + "de le recevoir."));

        calls.read(MANAGER, reception).andExpect(jsonPath("$.lines[0].parts").value(empty()))
                .andExpect(jsonPath("$.lines[0].category").doesNotExist());
    }

    @Test
    void refusesTheSameArticleTwiceWithTheSameSizeAndColour() throws Exception {
        String twice = "Le même article figure deux fois avec la même taille et la même couleur.";
        calls.sort(reception, line, null, newArticle("Polo", "M", "Bleu", "2000.00", 1),
                        newArticle(" polo ", " m", "BLEU", "2000.00", 1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(twice));
        calls.sort(reception, line, null, knownProduct(jean, "XL", null, 1), knownProduct(jean, "xl", null, 1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(twice));
        calls.sort(reception, line, null, newArticle("Polo", null, null, "2000.00", 1),
                        newArticle("Polo", "", " ", "2000.00", 1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(twice));
        assertThat(count("reception_part")).isZero();

        calls.sort(reception, line, null, newArticle("Polo", "M", "Bleu", "2000.00", 1),
                        newArticle("Polo", "M", "Rouge", "2000.00", 1), newArticle("Polo", "L", "Bleu", "2000.00", 1),
                        newArticle("Jean", "XL", null, "2000.00", 1), knownProduct(jean, "XL", null, 1),
                        newArticle("Polos", "M", "Bleu", "2000.00", 1), newArticle("M", "Polo", "Bleu", "2000.00", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].parts.length()").value(7));
    }

    @Test
    void refusesToSortMorePiecesThanWereReceived() throws Exception {
        calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 20),
                        newArticle("Polo", "L", null, "2000.00", 5))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le tri compte 25 pièce(s) pour 24 reçue(s)."));
        calls.sort(reception, line, 5, newArticle("Polo", "M", null, "2000.00", 6))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le tri compte 6 pièce(s) pour 5 reçue(s)."));
        calls.read(MANAGER, reception).andExpect(jsonPath("$.lines[0].countedQuantity").doesNotExist())
                .andExpect(jsonPath("$.lines[0].parts").value(empty()));
        calls.cartons(reception, line, 2, 6).andExpect(status().isOk());
        calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 13))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le tri compte 13 pièce(s) pour 12 reçue(s)."));

        calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 12)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].quantities.sorted").value(12));
        calls.sort(reception, line, 30, newArticle("Polo", "M", null, "2000.00", 30)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].quantities.gap").value(6));
    }

    @Test
    void validationCreatesTheNewArticlesAndAddsEveryPartToTheStockOfTheStore() throws Exception {
        UUID oran = shop.store("ORN1");
        UUID scanned = calls.lineId(calls.scan(reception, "900001", mango, shirts), 1);
        calls.sorting(MANAGER, reception, line, sortingBody(shirts, 22,
                newArticle("Polo", "M", "Bleu", "2000.00", 10),
                "{\"productName\": \"Polo\", \"size\": \"L\", \"colour\": \"Bleu\", \"purchasePrice\": 900.00, "
                        + "\"salePrice\": 2000.00, \"quantity\": 6}",
                knownProduct(jean, "xl", "NOIR", 6))).andExpect(status().isOk());
        calls.sorting(MANAGER, reception, scanned,
                sortingBody(shirts, null, newArticle("Veste", null, null, "6000.00", 12))).andExpect(status().isOk());

        calls.validate(MANAGER, reception).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reception.toString()))
                .andExpect(jsonPath("$.status").value("VALIDATED"))
                .andExpect(jsonPath("$.validatedAt").isNotEmpty())
                .andExpect(jsonPath("$.invoiced").value(true));

        calls.read(CASHIER, reception).andExpect(jsonPath("$.status").value("VALIDATED"))
                .andExpect(jsonPath("$.validatedAt").isNotEmpty())
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[0].expectedQuantity").value(24))
                .andExpect(jsonPath("$.lines[0].countedQuantity").value(22))
                .andExpect(jsonPath("$.lines[0].quantities.announced").value(24))
                .andExpect(jsonPath("$.lines[0].quantities.real").value(22))
                .andExpect(jsonPath("$.lines[0].quantities.gap").value(-2))
                .andExpect(jsonPath("$.lines[0].quantities.sorted").value(22))
                .andExpect(jsonPath("$.lines[0].parts.length()").value(3))
                .andExpect(jsonPath("$.lines[0].parts[0].productId").doesNotExist())
                .andExpect(jsonPath("$.lines[0].parts[0].productName").value("Polo"))
                .andExpect(jsonPath("$.lines[0].parts[2].productId").value(jean.toString()));
        Map<String, Object> polo = product("Polo");
        assertThat(polo.get("REFERENCE").toString()).matches("P-\\d{6}");
        assertThat(polo.get("BRAND_ID")).isEqualTo(zara);
        assertThat(polo.get("CATEGORY_ID")).isEqualTo(shirts);
        assertThat((BigDecimal) polo.get("PURCHASE_PRICE")).isEqualByComparingTo("850.00");
        assertThat((BigDecimal) polo.get("SALE_PRICE")).isEqualByComparingTo("2000.00");
        assertThat(polo.get("ALERT_THRESHOLD")).isEqualTo(0);
        assertThat(polo.get("ACTIVE")).isEqualTo(true);
        assertThat(jdbc.queryForList("select sku from product_variant where product_id = ? and colour = 'Bleu' "
                + "and barcode is null and active = true order by size desc", String.class, polo.get("ID")))
                .containsExactly(polo.get("REFERENCE") + "-01", polo.get("REFERENCE") + "-02");
        Map<String, Object> vest = product("Veste");
        assertThat(vest.get("BRAND_ID")).isEqualTo(mango);
        assertThat(vest.get("CATEGORY_ID")).isEqualTo(shirts);
        assertThat((BigDecimal) vest.get("PURCHASE_PRICE")).isEqualByComparingTo("0.00");
        assertThat((BigDecimal) vest.get("SALE_PRICE")).isEqualByComparingTo("6000.00");
        assertThat(count("product")).isEqualTo(3);
        assertThat(count("product_variant where product_id = '" + jean + "'")).isEqualTo(1);
        assertThat(read("select purchase_price from product where id = ?", BigDecimal.class, jean))
                .isEqualByComparingTo("100.00");
        assertThat(stock(jeanXl)).isEqualTo(9);
        assertThat(stock(variant("Polo", "size = 'M'"))).isEqualTo(10);
        assertThat(stock(variant("Polo", "size = 'L'"))).isEqualTo(6);
        assertThat(stock(variant("Veste", "size is null and colour is null"))).isEqualTo(12);
        assertThat(count("stock_level where store_id = '" + oran + "'")).isZero();
        List<Map<String, Object>> movements = jdbc.queryForList("select * from stock_movement "
                + "where type = 'RECEPTION' order by quantity");
        assertThat(movements).hasSize(4)
                .allSatisfy(movement -> {
                    assertThat(movement.get("DOCUMENT_TYPE")).isEqualTo("RECEPTION");
                    assertThat(movement.get("DOCUMENT_ID")).isEqualTo(reception);
                    assertThat(movement.get("STORE_ID")).isEqualTo(algiers);
                    assertThat(movement.get("USER_ID")).isEqualTo(ShopFixture.USER_ID);
                });
        assertThat(movements).extracting(movement -> movement.get("QUANTITY")).containsExactly(6, 6, 10, 12);
        assertThat(movements).filteredOn(movement -> jeanXl.equals(movement.get("VARIANT_ID")))
                .extracting(movement -> movement.get("QUANTITY_AFTER")).containsExactly(9);
    }

    @Test
    void anArticleSortedOnSeveralLinesOfOneBrandBecomesOneProduct() throws Exception {
        UUID first = calls.lineId(calls.scan(reception, "A", mango, null), 1);
        UUID second = calls.lineId(calls.scan(reception, "B", mango, trousers), 2);
        UUID third = calls.lineId(calls.scan(reception, "C", mango, shirts), 3);
        calls.sort(reception, line, 5, newArticle("Polo", "S", null, "1000.00", 5)).andExpect(status().isOk());
        calls.sort(reception, first, null, newArticle("Polo", "M", null, "2000", 12)).andExpect(status().isOk());
        calls.sorting(MANAGER, reception, second, sortingBody(trousers, null,
                "{\"productName\": \" POLO \", \"size\": \"L\", \"purchasePrice\": 700.00, \"salePrice\": 2000.00, "
                        + "\"quantity\": 4}",
                newArticle("polo", "m", null, "2000.0", 8))).andExpect(status().isOk());
        calls.sorting(MANAGER, reception, third, sortingBody(shirts, null,
                newArticle("Polo", "XL", null, "2000.00", 12))).andExpect(status().isOk());

        calls.validate(MANAGER, reception).andExpect(status().isOk());

        assertThat(count("product where lower(name) = 'polo'")).isEqualTo(2);
        Map<String, Object> polo = jdbc.queryForMap("select * from product where name = 'Polo' and brand_id = ?",
                mango);
        assertThat(polo.get("CATEGORY_ID")).isEqualTo(trousers);
        assertThat((BigDecimal) polo.get("PURCHASE_PRICE")).isEqualByComparingTo("700.00");
        assertThat((BigDecimal) polo.get("SALE_PRICE")).isEqualByComparingTo("2000.00");
        assertThat(jdbc.queryForList("select size from product_variant where product_id = ? order by sku",
                String.class, polo.get("ID"))).containsExactly("M", "L", "XL");
        UUID medium = read("select id from product_variant where product_id = ? and size = 'M'", UUID.class,
                polo.get("ID"));
        assertThat(stock(medium)).isEqualTo(20);
        assertThat(jdbc.queryForList("select quantity_after from stock_movement where variant_id = ? "
                + "order by quantity_after", Integer.class, medium)).containsExactly(12, 20);
        assertThat(read("select category_id from product where name = 'Polo' and brand_id = ?", UUID.class, zara))
                .isNull();
    }

    @Test
    void refusesToValidateANewArticleThatHasTwoSalePrices() throws Exception {
        calls.scan(reception, "A", zara, shirts).andExpect(status().isOk());
        UUID scanned = calls.lineId(calls.scan(reception, "B", zara, trousers), 1);
        calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 12)).andExpect(status().isOk());
        calls.sort(reception, scanned, null, newArticle("polo", "L", null, "2100.00", 12))
                .andExpect(status().isOk());

        calls.validate(MANAGER, reception).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'article « Polo » a plusieurs prix de vente : "
                        + "gardez-en un seul avant de valider."));

        calls.read(MANAGER, reception).andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.validatedAt").doesNotExist());
        assertThat(count("stock_movement where type = 'RECEPTION'")).isZero();
        calls.sort(reception, scanned, null, newArticle("polo", "L", null, "2000", 12)).andExpect(status().isOk());
        calls.validate(MANAGER, reception).andExpect(status().isOk());
        assertThat(count("product where name = 'Polo'")).isEqualTo(1);
    }

    @Test
    void aKnownProductReceivesANewVariantOrFillsTheOneItHasEvenInactive() throws Exception {
        calls.send(MANAGER, put("/api/products/{id}/variants/{variantId}", jean, jeanXl),
                "{\"size\": \"XL\", \"colour\": \"Noir\", \"active\": false}").andExpect(status().isOk());
        calls.sort(reception, line, null, knownProduct(jean, "XL", "noir", 4), knownProduct(jean, "M", "Noir", 20))
                .andExpect(status().isOk());

        calls.validate(MANAGER, reception).andExpect(status().isOk());

        assertThat(stock(jeanXl)).isEqualTo(7);
        assertThat(read("select active from product_variant where id = ?", Boolean.class, jeanXl)).isFalse();
        Map<String, Object> medium = jdbc.queryForMap("select * from product_variant where product_id = ? "
                + "and size = 'M'", jean);
        assertThat(medium.get("SKU")).isEqualTo("JEAN-1-02");
        assertThat(medium.get("COLOUR")).isEqualTo("Noir");
        assertThat(medium.get("ACTIVE")).isEqualTo(true);
        assertThat(stock((UUID) medium.get("ID"))).isEqualTo(20);
        assertThat(count("product")).isEqualTo(1);
    }

    @Test
    void refusesToValidateAReceptionWithoutLineOrWithALineThatIsNotSorted() throws Exception {
        UUID empty = calls.created(algiers, "Vide");
        calls.validate(MANAGER, empty).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette réception n'a aucune ligne."));
        UUID scanned = calls.lineId(calls.scan(reception, "A", mango, null), 1);
        String unsorted = "Toutes les lignes doivent être triées avant la validation.";
        calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 24)).andExpect(status().isOk());
        calls.validate(MANAGER, reception).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(unsorted));
        calls.sort(reception, scanned, null, newArticle("Veste", null, null, "6000.00", 11))
                .andExpect(status().isOk());
        calls.validate(MANAGER, reception).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(unsorted));
        calls.sort(reception, scanned, null, newArticle("Veste", null, null, "6000.00", 12))
                .andExpect(status().isOk());
        calls.cartons(reception, line, 1, 12).andExpect(status().isOk());
        calls.validate(MANAGER, reception).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(unsorted));

        calls.read(MANAGER, reception).andExpect(jsonPath("$.status").value("DRAFT"));
        calls.read(MANAGER, empty).andExpect(jsonPath("$.status").value("DRAFT"));
        assertThat(count("product")).isEqualTo(1);
        assertThat(count("stock_movement where type = 'RECEPTION'")).isZero();
    }

    @Test
    void aLineCountedAtZeroIsSortedAndItsGapStaysReadable() throws Exception {
        calls.sort(reception, line, 0).andExpect(status().isOk());

        calls.validate(MANAGER, reception).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALIDATED"))
                .andExpect(jsonPath("$.lines[0].quantities.announced").value(24))
                .andExpect(jsonPath("$.lines[0].quantities.real").value(0))
                .andExpect(jsonPath("$.lines[0].quantities.gap").value(-24));
        assertThat(count("stock_movement where type = 'RECEPTION'")).isZero();
        assertThat(count("product")).isEqualTo(1);
    }

    @Test
    void aSecondValidationIsRefusedAndAValidatedReceptionNeverChanges() throws Exception {
        calls.sort(reception, line, 22, newArticle("Polo", "M", null, "2000.00", 22)).andExpect(status().isOk());
        calls.validate(MANAGER, reception).andExpect(status().isOk());

        calls.validate(MANAGER, reception).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.invoice(MANAGER, reception).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.scan(reception, "900777", zara, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.cartons(reception, line, 4, 6).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.sort(reception, line, 0).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.removeLine(MANAGER, reception, line).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.cancel(MANAGER, reception).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));

        calls.read(MANAGER, reception).andExpect(jsonPath("$.status").value("VALIDATED"))
                .andExpect(jsonPath("$.invoiced").value(true))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].cartons.count").value(0))
                .andExpect(jsonPath("$.lines[0].countedQuantity").value(22))
                .andExpect(jsonPath("$.lines[0].quantities.gap").value(-2))
                .andExpect(jsonPath("$.lines[0].parts.length()").value(1))
                .andExpect(jsonPath("$.lines[0].parts[0].quantity").value(22));
        assertThat(stock(variant("Polo", "size = 'M'"))).isEqualTo(22);
        assertThat(count("stock_movement where type = 'RECEPTION'")).isEqualTo(1);
        assertThat(count("product where name = 'Polo'")).isEqualTo(1);
    }

    private void deactivateJean() throws Exception {
        calls.send(MANAGER, put("/api/products/{id}", jean), """
                {"name": "Jean", "purchasePrice": 100.00, "salePrice": 900.00, "alertThreshold": 2, "active": false}
                """).andExpect(status().isOk());
    }

    private static void expectInvalid(ResultActions answer, String field) throws Exception {
        answer.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['" + field + "']").isNotEmpty());
    }

    private Map<String, Object> product(String name) {
        entityManager.flush();
        return jdbc.queryForMap("select * from product where name = ?", name);
    }

    private UUID variant(String productName, String condition) {
        return read("select v.id from product_variant v join product p on p.id = v.product_id where p.name = ? and "
                + condition, UUID.class, productName);
    }

    private int stock(UUID variantId) {
        entityManager.flush();
        List<Integer> quantity = jdbc.queryForList(
                "select quantity from stock_level where variant_id = ? and store_id = ?", Integer.class,
                variantId, algiers);
        return quantity.isEmpty() ? 0 : quantity.get(0);
    }

    private int count(String tableAndCondition) {
        return read("select count(*) from " + tableAndCondition, Integer.class);
    }

    private <T> T read(String sql, Class<T> type, Object... arguments) {
        entityManager.flush();
        return jdbc.queryForObject(sql, type, arguments);
    }
}
