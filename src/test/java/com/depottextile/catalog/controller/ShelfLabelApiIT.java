package com.depottextile.catalog.controller;

import static com.depottextile.catalog.controller.CatalogApiTestSupport.cashier;
import static com.depottextile.catalog.controller.CatalogApiTestSupport.manager;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.catalog.VariantCatalog;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ShelfLabelApiIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository products;

    @Autowired
    private VariantCatalog catalog;

    private Product product;
    private UUID blackId;

    @BeforeEach
    void saveTShirt() {
        product = new Product("TS-030", "T-shirt coton", new BigDecimal("800.00"), new BigDecimal("1500.00"));
        product.addVariant("TS-030-A", "M", "Noir").setBarcode("6130000000401");
        product.addVariant("TS-030-B", "L", "Blanc").setActive(false);
        product = products.saveAndFlush(product);
        blackId = product.getVariants().get(0).getId();
    }

    @Test
    void labelCarriesTheVariantIdentifierAsQrContentAndTheCurrentPrice() throws Exception {
        mockMvc.perform(get("/api/products/{id}/labels", product.getId()).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].variantId").value(blackId.toString()))
                .andExpect(jsonPath("$[0].qrContent").value(blackId.toString()))
                .andExpect(jsonPath("$[0].productReference").value("TS-030"))
                .andExpect(jsonPath("$[0].productName").value("T-shirt coton"))
                .andExpect(jsonPath("$[0].sku").value("TS-030-A"))
                .andExpect(jsonPath("$[0].size").value("M"))
                .andExpect(jsonPath("$[0].colour").value("Noir"))
                .andExpect(jsonPath("$[0].salePrice").value(1500.00));
    }

    @Test
    void labelsAreForManagersAndKnownProducts() throws Exception {
        mockMvc.perform(get("/api/products/{id}/labels", product.getId()).with(cashier()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/products/{id}/labels", UUID.randomUUID()).with(manager()))
                .andExpect(status().isNotFound());
    }

    @Test
    void scannedTextIsReadAsQrIdentifierThenBarcodeThenSku() {
        assertThat(catalog.findByScan(" " + blackId + " ")).get().extracting("sku").isEqualTo("TS-030-A");
        assertThat(catalog.findByScan("6130000000401")).get().extracting("id").isEqualTo(blackId);
        assertThat(catalog.findByScan("TS-030-B")).get().extracting("active").isEqualTo(false);
        assertThat(catalog.findByScan(UUID.randomUUID().toString())).isEmpty();
        assertThat(catalog.findByScan("inconnu")).isEmpty();
        assertThat(catalog.findById(blackId)).get().extracting("salePrice").isEqualTo(new BigDecimal("1500.00"));
    }
}
