package com.depottextile.catalog.controller;

import static com.depottextile.catalog.controller.CatalogApiTestSupport.cashier;
import static com.depottextile.catalog.controller.CatalogApiTestSupport.manager;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.entity.ProductVariant;
import com.depottextile.catalog.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.UUID;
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
class VariantEditApiIT {

    private static final String DUPLICATE = "Ce produit a déjà une variante avec cette taille et cette couleur.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository products;

    @Test
    void givesASizeAndAColourToAVariantThatHadNoneAndKeepsItsSku() throws Exception {
        Product lot = product("LOT-001");
        ProductVariant single = lot.addVariant("LOT-001-01", null, null);
        single.setBarcode("6130000000901");
        products.saveAndFlush(lot);

        edit(lot, single, "{\"size\": \"M\", \"colour\": \"Rouge\", \"barcode\": \"6130000000901\", \"active\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(single.getId().toString()))
                .andExpect(jsonPath("$.sku").value("LOT-001-01"))
                .andExpect(jsonPath("$.size").value("M"))
                .andExpect(jsonPath("$.colour").value("Rouge"))
                .andExpect(jsonPath("$.barcode").value("6130000000901"))
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(get("/api/products/{id}", lot.getId()).with(manager()))
                .andExpect(jsonPath("$.variants.length()").value(1))
                .andExpect(jsonPath("$.variants[0].sku").value("LOT-001-01"))
                .andExpect(jsonPath("$.variants[0].size").value("M"))
                .andExpect(jsonPath("$.variants[0].colour").value("Rouge"));
        assertThat(single.getSize()).isEqualTo("M");
        assertThat(single.getColour()).isEqualTo("Rouge");
    }

    @Test
    void trimsSizeAndColourAndReadsABlankOneAsNone() throws Exception {
        Product shirt = product("TS-020");
        ProductVariant variant = shirt.addVariant("TS-020-M", "M", "Noir");
        products.saveAndFlush(shirt);

        edit(shirt, variant, "{\"size\": \"   \", \"colour\": \"  Rouge \", \"active\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").doesNotExist())
                .andExpect(jsonPath("$.colour").value("Rouge"));
        assertThat(variant.getSize()).isNull();
        assertThat(variant.getColour()).isEqualTo("Rouge");

        edit(shirt, variant, "{\"size\": \" XL \", \"colour\": \"\", \"active\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value("XL"))
                .andExpect(jsonPath("$.colour").doesNotExist());
        assertThat(variant.getColour()).isNull();
    }

    @Test
    void replacesEveryEditableFieldSoAnAbsentOneIsCleared() throws Exception {
        Product shirt = product("TS-020");
        ProductVariant variant = shirt.addVariant("TS-020-M", "M", "Noir");
        variant.setBarcode("6130000000902");
        products.saveAndFlush(shirt);

        edit(shirt, variant, "{\"active\": false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("TS-020-M"))
                .andExpect(jsonPath("$.size").doesNotExist())
                .andExpect(jsonPath("$.colour").doesNotExist())
                .andExpect(jsonPath("$.barcode").doesNotExist())
                .andExpect(jsonPath("$.active").value(false));
        assertThat(variant.getSize()).isNull();
        assertThat(variant.getColour()).isNull();
        assertThat(variant.getBarcode()).isNull();
        assertThat(variant.isActive()).isFalse();
    }

    @Test
    void refusesTheCombinationOfAnotherVariantWhateverTheCase() throws Exception {
        Product shirt = product("TS-020");
        shirt.addVariant("TS-020-M", "M", "Noir");
        ProductVariant large = shirt.addVariant("TS-020-L", "L", "Noir");
        products.saveAndFlush(shirt);

        edit(shirt, large, "{\"size\": \"M\", \"colour\": \"Noir\", \"active\": true}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(DUPLICATE));
        edit(shirt, large, "{\"size\": \" m \", \"colour\": \"NOIR\", \"active\": false}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(DUPLICATE));

        assertThat(large.getSize()).isEqualTo("L");
        assertThat(large.getColour()).isEqualTo("Noir");
        assertThat(large.isActive()).isTrue();
    }

    @Test
    void refusesASecondVariantWithoutSizeOrColourOrWithTheSameSizeAndNoColour() throws Exception {
        Product shirt = product("TS-020");
        shirt.addVariant("TS-020-00", null, null);
        shirt.addVariant("TS-020-M", "M", null);
        ProductVariant large = shirt.addVariant("TS-020-L", "L", null);
        products.saveAndFlush(shirt);

        edit(shirt, large, "{\"active\": true}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(DUPLICATE));
        edit(shirt, large, "{\"size\": \"M\", \"active\": true}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(DUPLICATE));
        edit(shirt, large, "{\"size\": \"M\", \"colour\": \"Noir\", \"active\": true}").andExpect(status().isOk());
        edit(shirt, large, "{\"colour\": \"Noir\", \"active\": true}").andExpect(status().isOk());

        assertThat(large.getSize()).isNull();
        assertThat(large.getColour()).isEqualTo("Noir");
    }

    @Test
    void acceptsItsOwnCombinationUnchangedOrWrittenInAnotherCase() throws Exception {
        Product shirt = product("TS-020");
        ProductVariant variant = shirt.addVariant("TS-020-M", "M", "Noir");
        shirt.addVariant("TS-020-L", "L", "Noir");
        products.saveAndFlush(shirt);

        edit(shirt, variant, "{\"size\": \"M\", \"colour\": \"Noir\", \"active\": true}")
                .andExpect(status().isOk());
        edit(shirt, variant, "{\"size\": \" m\", \"colour\": \"NOIR \", \"active\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value("m"))
                .andExpect(jsonPath("$.colour").value("NOIR"));

        assertThat(variant.getSize()).isEqualTo("m");
    }

    @Test
    void acceptsTheCombinationOfAVariantOfAnotherProduct() throws Exception {
        Product shirt = product("TS-020");
        ProductVariant variant = shirt.addVariant("TS-020-L", "L", "Noir");
        products.saveAndFlush(shirt);
        Product other = product("TS-021");
        other.addVariant("TS-021-M", "M", "Noir");
        products.saveAndFlush(other);

        edit(shirt, variant, "{\"size\": \"M\", \"colour\": \"Noir\", \"active\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value("M"));
    }

    @Test
    void theSameRequestSentTwiceGivesTheSameAnswer() throws Exception {
        Product lot = product("LOT-001");
        ProductVariant single = lot.addVariant("LOT-001-01", null, null);
        products.saveAndFlush(lot);
        String body = "{\"size\": \"M\", \"colour\": \"Rouge\", \"barcode\": \"6130000000903\", \"active\": true}";

        String first = edit(lot, single, body).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String second = edit(lot, single, body).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(second).isEqualTo(first).contains("\"size\":\"M\"").contains("6130000000903");
        assertThat(lot.getVariants()).hasSize(1);
    }

    @Test
    void refusesASizeOrAColourTooLongAndAMissingActivity() throws Exception {
        Product shirt = product("TS-020");
        ProductVariant variant = shirt.addVariant("TS-020-M", "M", "Noir");
        products.saveAndFlush(shirt);

        edit(shirt, variant, "{\"size\": \"%s\", \"active\": true}".formatted("x".repeat(31)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.size").isNotEmpty());
        edit(shirt, variant, "{\"colour\": \"%s\", \"active\": true}".formatted("x".repeat(51)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.colour").isNotEmpty());
        edit(shirt, variant, "{\"size\": \"L\", \"colour\": \"Rouge\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.active").isNotEmpty());
        edit(shirt, variant, "{\"size\": \"%s\", \"colour\": \"%s\", \"active\": true}"
                .formatted("x".repeat(30), "y".repeat(50))).andExpect(status().isOk());

        assertThat(variant.getSize()).hasSize(30);
        assertThat(variant.getColour()).hasSize(50);
    }

    @Test
    void aCashierCannotRelabelAVariant() throws Exception {
        Product shirt = product("TS-020");
        ProductVariant variant = shirt.addVariant("TS-020-M", "M", "Noir");
        products.saveAndFlush(shirt);

        mockMvc.perform(put("/api/products/{id}/variants/{variantId}", shirt.getId(), variant.getId())
                        .with(cashier()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\": \"L\", \"colour\": \"Rouge\", \"active\": true}"))
                .andExpect(status().isForbidden());

        assertThat(variant.getSize()).isEqualTo("M");
        assertThat(variant.getColour()).isEqualTo("Noir");
    }

    @Test
    void doesNotFindAVariantThroughAnotherProductOrAnUnknownOne() throws Exception {
        Product shirt = product("TS-020");
        ProductVariant variant = shirt.addVariant("TS-020-M", "M", "Noir");
        products.saveAndFlush(shirt);
        Product other = products.saveAndFlush(product("TS-021"));
        String body = "{\"size\": \"L\", \"colour\": \"Rouge\", \"active\": true}";

        edit(other, variant, body).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Variante introuvable."));
        mockMvc.perform(put("/api/products/{id}/variants/{variantId}", UUID.randomUUID(), variant.getId())
                        .with(manager()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Variante introuvable."));

        assertThat(variant.getSize()).isEqualTo("M");
    }

    private ResultActions edit(Product product, ProductVariant variant, String body) throws Exception {
        return mockMvc.perform(put("/api/products/{id}/variants/{variantId}", product.getId(), variant.getId())
                .with(manager()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static Product product(String reference) {
        return new Product(reference, "Article " + reference, new BigDecimal("800.00"), new BigDecimal("1500.00"));
    }
}
