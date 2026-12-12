package com.depottextile.catalog.controller;

import static com.depottextile.catalog.controller.CatalogApiTestSupport.cashier;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class VariantLookupApiIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository products;

    private UUID variantId;

    @BeforeEach
    void saveTShirt() {
        Product product = new Product("TS-020", "T-shirt coton", new BigDecimal("800.00"), new BigDecimal("1500.00"));
        product.addVariant("TS-020-M-BLK", "M", "Noir").setBarcode("6130000000208");
        variantId = products.saveAndFlush(product).getVariants().get(0).getId();
    }

    @Test
    void cashierFindsVariantByBarcodeWithItsSalePriceButNotItsPurchasePrice() throws Exception {
        expectTShirt(mockMvc.perform(get("/api/variants/by-barcode/{barcode}", "6130000000208").with(cashier())))
                .andExpect(jsonPath("$.purchasePrice").doesNotExist());
    }

    @Test
    void cashierFindsVariantBySku() throws Exception {
        expectTShirt(mockMvc.perform(get("/api/variants/by-sku/{sku}", "TS-020-M-BLK").with(cashier())));
    }

    @Test
    void cashierFindsVariantByTheIdentifierCarriedByItsQrCode() throws Exception {
        expectTShirt(mockMvc.perform(get("/api/variants/{id}", variantId).with(cashier())));
    }

    @Test
    void answersNotFoundForUnknownCodes() throws Exception {
        mockMvc.perform(get("/api/variants/by-barcode/{barcode}", "0000000000000").with(cashier()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Aucun article ne correspond à ce code."));
        mockMvc.perform(get("/api/variants/by-sku/{sku}", "NOPE").with(cashier()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/variants/{id}", UUID.randomUUID()).with(cashier()))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsRequestWithoutToken() throws Exception {
        mockMvc.perform(get("/api/variants/{id}", variantId)).andExpect(status().isUnauthorized());
    }

    private ResultActions expectTShirt(ResultActions result) throws Exception {
        return result.andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(variantId.toString()))
                .andExpect(jsonPath("$.sku").value("TS-020-M-BLK"))
                .andExpect(jsonPath("$.barcode").value("6130000000208"))
                .andExpect(jsonPath("$.size").value("M"))
                .andExpect(jsonPath("$.colour").value("Noir"))
                .andExpect(jsonPath("$.productReference").value("TS-020"))
                .andExpect(jsonPath("$.productName").value("T-shirt coton"))
                .andExpect(jsonPath("$.salePrice").value(1500.00))
                .andExpect(jsonPath("$.active").value(true));
    }
}
