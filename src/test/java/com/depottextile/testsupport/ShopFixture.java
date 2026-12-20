package com.depottextile.testsupport;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Builds a shop through the API of each module, so a test never reaches into another module. */
public final class ShopFixture {

    public static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000aa");

    private final MockMvc mockMvc;

    public ShopFixture(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    public static RequestPostProcessor role(String role) {
        return jwt().jwt(token -> token.subject(USER_ID.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    public static String identified(String productCreation) {
        return productCreation.replaceFirst("\\{", "{\"requestId\": \"%s\", ".formatted(UUID.randomUUID()));
    }

    public UUID store(String code) throws Exception {
        return created(post("/api/stores"), """
                {"code": "%s", "name": "Boutique %s", "address": "12 rue Didouche", "phone": "021 00 00 00",
                 "receiptHeader": "Bienvenue", "receiptFooter": "Merci"}
                """.formatted(code, code), "$.id");
    }

    public UUID register(UUID storeId, String code) throws Exception {
        return created(post("/api/stores/{id}/registers", storeId),
                "{\"code\": \"%s\", \"name\": \"Caisse %s\"}".formatted(code, code), "$.id");
    }

    public UUID variant(String sku, String barcode, String salePrice) throws Exception {
        return created(post("/api/products"), identified("""
                {"name": "Article %s", "purchasePrice": 100.00, "salePrice": %s, "alertThreshold": 0,
                 "variants": [{"sku": "%s", "barcode": "%s", "size": "M", "colour": "Noir"}]}
                """.formatted(sku, salePrice, sku, barcode)), "$.variants[0].id");
    }

    public void stock(UUID variantId, UUID storeId, int quantity) throws Exception {
        mockMvc.perform(post("/api/stock/corrections").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"variantId": "%s", "storeId": "%s", "countedQuantity": %d, "reason": "Stock initial"}
                                """.formatted(variantId, storeId, quantity)))
                .andExpect(status().isOk());
    }

    public UUID openSession(UUID registerId, String openingFloat) throws Exception {
        String response = mockMvc.perform(post("/api/cash-sessions").with(role("CASHIER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\": \"%s\", \"openingFloat\": %s}".formatted(registerId, openingFloat)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(response, "$.id"));
    }

    private UUID created(MockHttpServletRequestBuilder request, String body, String idPath) throws Exception {
        String response = mockMvc.perform(request.with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(response, idPath));
    }
}
