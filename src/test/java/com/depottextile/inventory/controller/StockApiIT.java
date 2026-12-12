package com.depottextile.inventory.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.inventory.InsufficientStockException;
import com.depottextile.inventory.StockChange;
import com.depottextile.inventory.StockLedger;
import com.depottextile.inventory.StockMovementType;
import com.depottextile.inventory.repository.StockMovementRepository;
import com.depottextile.testsupport.ShopFixture;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class StockApiIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StockLedger ledger;

    @Autowired
    private StockMovementRepository movements;

    private ShopFixture shop;
    private UUID algiers;
    private UUID oran;
    private UUID variant;

    @BeforeEach
    void openShop() throws Exception {
        shop = new ShopFixture(mockMvc);
        algiers = shop.store("ALG1");
        oran = shop.store("ORN1");
        variant = shop.variant("TS-M-BLK", "6130000000301", "1500.00");
    }

    @Test
    void correctionSetsCountedQuantityAndRecordsMovementWithUserAndReason() throws Exception {
        correct(algiers, 10, "Inventaire initial").andExpect(status().isOk())
                .andExpect(jsonPath("$.variantId").value(variant.toString()))
                .andExpect(jsonPath("$.storeId").value(algiers.toString()))
                .andExpect(jsonPath("$.quantity").value(10));
        correct(algiers, 7, "Trois articles abîmés").andExpect(jsonPath("$.quantity").value(7));

        mockMvc.perform(get("/api/stock/movements").param("variantId", variant.toString())
                        .param("storeId", algiers.toString()).param("sort", "quantity,asc").with(role("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].type").value("CORRECTION"))
                .andExpect(jsonPath("$.content[0].quantity").value(-3))
                .andExpect(jsonPath("$.content[0].quantityAfter").value(7))
                .andExpect(jsonPath("$.content[0].reason").value("Trois articles abîmés"))
                .andExpect(jsonPath("$.content[0].userId").value(ShopFixture.USER_ID.toString()))
                .andExpect(jsonPath("$.content[0].occurredAt").isNotEmpty())
                .andExpect(jsonPath("$.content[1].quantity").value(10));
    }

    @Test
    void totalStockIsTheSumOfTheStores() throws Exception {
        correct(algiers, 10, "Inventaire").andExpect(status().isOk());
        correct(oran, 5, "Inventaire").andExpect(status().isOk());

        mockMvc.perform(get("/api/stock/variants/{id}", variant).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(15))
                .andExpect(jsonPath("$.stores.length()").value(2));
        mockMvc.perform(get("/api/stock/stores/{id}", oran).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].variantId").value(variant.toString()))
                .andExpect(jsonPath("$.content[0].quantity").value(5))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void variantNeverCountedHasNoStock() throws Exception {
        mockMvc.perform(get("/api/stock/variants/{id}", variant).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.stores.length()").value(0));
    }

    @Test
    void correctionToTheSameQuantityRecordsNoMovement() throws Exception {
        correct(algiers, 4, "Inventaire").andExpect(status().isOk());
        correct(algiers, 4, "Recomptage").andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(4));

        assertThat(movements.count()).isEqualTo(1);
    }

    @Test
    void correctionNeedsManagerReasonAndPositiveCount() throws Exception {
        mockMvc.perform(post("/api/stock/corrections").with(role("CASHIER")).contentType(MediaType.APPLICATION_JSON)
                        .content(correction(algiers, 3, "Inventaire")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/stock/movements").with(role("CASHIER"))).andExpect(status().isForbidden());
        correct(algiers, 3, " ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").isNotEmpty());
        correct(algiers, -1, "Inventaire").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.countedQuantity").isNotEmpty());
        mockMvc.perform(get("/api/stock/variants/{id}", variant)).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsCorrectionOfUnknownVariantOrStore() throws Exception {
        correct(UUID.randomUUID(), 3, "Inventaire").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La boutique indiquée n'existe pas."));
        mockMvc.perform(post("/api/stock/corrections").with(role("MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"variantId": "%s", "storeId": "%s", "countedQuantity": 3, "reason": "Inventaire"}
                                """.formatted(UUID.randomUUID(), algiers)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("L'article indiqué n'existe pas."));
    }

    @Test
    void ledgerRemovesStockAndRecordsTheDocumentThatCausedIt() throws Exception {
        correct(algiers, 5, "Inventaire").andExpect(status().isOk());
        UUID saleId = UUID.randomUUID();

        int left = ledger.apply(sale(-2, saleId));

        assertThat(left).isEqualTo(3);
        assertThat(ledger.quantityOf(variant, algiers)).isEqualTo(3);
        assertThat(ledger.quantityOf(variant, oran)).isZero();
        assertThat(movements.findAll()).filteredOn(movement -> movement.getType() == StockMovementType.SALE)
                .singleElement()
                .satisfies(movement -> {
                    assertThat(movement.getQuantity()).isEqualTo(-2);
                    assertThat(movement.getQuantityAfter()).isEqualTo(3);
                    assertThat(movement.getDocumentType()).isEqualTo("SALE");
                    assertThat(movement.getDocumentId()).isEqualTo(saleId);
                    assertThat(movement.getStoreId()).isEqualTo(algiers);
                });
    }

    @Test
    void stockNeverGoesBelowZero() throws Exception {
        correct(algiers, 1, "Inventaire").andExpect(status().isOk());

        assertThatThrownBy(() -> ledger.apply(sale(-2, UUID.randomUUID())))
                .isInstanceOf(InsufficientStockException.class);
        assertThatThrownBy(() -> ledger.apply(new StockChange(variant, oran, -1, StockMovementType.TRANSFER,
                ShopFixture.USER_ID, null, null, "Transfert")))
                .isInstanceOf(InsufficientStockException.class);

        assertThat(ledger.quantityOf(variant, algiers)).isEqualTo(1);
        assertThat(ledger.quantityOf(variant, oran)).isZero();
        assertThat(movements.count()).isEqualTo(1);
    }

    @Test
    void movementsAreFilteredByVariantByStoreByBothOrNotAtAll() throws Exception {
        UUID other = shop.variant("TS-L-BLK", "6130000000302", "1500.00");
        correct(algiers, 10, "Inventaire").andExpect(status().isOk());
        correct(oran, 5, "Inventaire").andExpect(status().isOk());
        shop.stock(other, algiers, 2);

        movementsOf(variant, null).andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[?(@.variantId != '%s')]".formatted(variant)).isEmpty());
        movementsOf(null, algiers).andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[?(@.storeId != '%s')]".formatted(algiers)).isEmpty());
        movementsOf(other, algiers).andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].quantity").value(2));
        movementsOf(other, oran).andExpect(jsonPath("$.page.totalElements").value(0));
        movementsOf(null, null).andExpect(jsonPath("$.page.totalElements").value(3));
    }

    private ResultActions movementsOf(UUID variantId, UUID storeId) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/stock/movements").with(role("MANAGER"));
        if (variantId != null) {
            request.param("variantId", variantId.toString());
        }
        if (storeId != null) {
            request.param("storeId", storeId.toString());
        }
        return mockMvc.perform(request).andExpect(status().isOk());
    }

    private StockChange sale(int quantity, UUID saleId) {
        return new StockChange(variant, algiers, quantity, StockMovementType.SALE, ShopFixture.USER_ID, "SALE",
                saleId, null);
    }

    private ResultActions correct(UUID storeId, int counted, String reason) throws Exception {
        return mockMvc.perform(post("/api/stock/corrections").with(role("MANAGER"))
                .contentType(MediaType.APPLICATION_JSON).content(correction(storeId, counted, reason)));
    }

    private String correction(UUID storeId, int counted, String reason) {
        return """
                {"variantId": "%s", "storeId": "%s", "countedQuantity": %d, "reason": "%s"}
                """.formatted(variant, storeId, counted, reason);
    }
}
