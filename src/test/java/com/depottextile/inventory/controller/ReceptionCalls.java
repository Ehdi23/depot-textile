package com.depottextile.inventory.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The calls the register application sends for a reception, written once for every test. */
final class ReceptionCalls {

    static final String MANAGER = "MANAGER";
    static final String CASHIER = "CASHIER";

    private final MockMvc mockMvc;

    ReceptionCalls(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    UUID brand(String name) throws Exception {
        return named("/api/brands", name);
    }

    UUID category(String name) throws Exception {
        return named("/api/categories", name);
    }

    ResultActions create(String as, UUID requestId, UUID storeId, String label) throws Exception {
        return send(as, post("/api/receptions"), "{\"requestId\": %s, \"storeId\": %s, \"label\": %s}"
                .formatted(quoted(requestId), quoted(storeId), quoted(label)));
    }

    UUID created(UUID storeId, String label) throws Exception {
        return idOf(create(CASHIER, UUID.randomUUID(), storeId, label).andExpect(status().isCreated()), "$.id");
    }

    ResultActions read(String as, UUID id) throws Exception {
        return mockMvc.perform(get("/api/receptions/{id}", id).with(role(as)));
    }

    ResultActions invoice(String as, UUID id, String... lines) throws Exception {
        return send(as, put("/api/receptions/{id}/invoice", id), "{\"lines\": [" + String.join(",", lines) + "]}");
    }

    static String invoiceLine(String label, UUID brandId, UUID categoryId, Object quantity, Object price) {
        return "{\"label\": %s, \"brandId\": %s, \"categoryId\": %s, \"quantity\": %s, \"purchasePrice\": %s}"
                .formatted(quoted(label), quoted(brandId), quoted(categoryId), quantity, price);
    }

    ResultActions scan(String as, UUID id, String body) throws Exception {
        return send(as, post("/api/receptions/{id}/scans", id), body);
    }

    ResultActions scan(UUID id, String code, UUID brandId, UUID categoryId) throws Exception {
        return scan(CASHIER, id, scanBody(UUID.randomUUID(), code, brandId, categoryId, 12));
    }

    static String scanBody(UUID requestId, String code, UUID brandId, UUID categoryId, Object pieces) {
        return "{\"requestId\": %s, \"code\": %s, \"brandId\": %s, \"categoryId\": %s, \"piecesPerCarton\": %s}"
                .formatted(quoted(requestId), quoted(code), quoted(brandId), quoted(categoryId), pieces);
    }

    ResultActions cartons(String as, UUID id, UUID lineId, String body) throws Exception {
        return send(as, put("/api/receptions/{id}/lines/{lineId}/cartons", id, lineId), body);
    }

    ResultActions cartons(UUID id, UUID lineId, int count, int pieces) throws Exception {
        return cartons(CASHIER, id, lineId, "{\"count\": %d, \"piecesPerCarton\": %d}".formatted(count, pieces));
    }

    ResultActions removeLine(String as, UUID id, UUID lineId) throws Exception {
        return mockMvc.perform(delete("/api/receptions/{id}/lines/{lineId}", id, lineId).with(role(as)));
    }

    ResultActions sorting(String as, UUID id, UUID lineId, String body) throws Exception {
        return send(as, put("/api/receptions/{id}/lines/{lineId}/sorting", id, lineId), body);
    }

    ResultActions sort(UUID id, UUID lineId, Integer counted, String... parts) throws Exception {
        return sorting(MANAGER, id, lineId, sortingBody(null, counted, parts));
    }

    static String sortingBody(UUID categoryId, Integer counted, String... parts) {
        return "{\"categoryId\": %s, \"countedQuantity\": %s, \"parts\": [%s]}"
                .formatted(quoted(categoryId), counted, String.join(",", parts));
    }

    static String newArticle(String name, String size, String colour, Object salePrice, int quantity) {
        return "{\"productId\": null, \"productName\": %s, \"size\": %s, \"colour\": %s, \"salePrice\": %s, "
                .formatted(quoted(name), quoted(size), quoted(colour), salePrice) + "\"quantity\": " + quantity + "}";
    }

    static String knownProduct(UUID productId, String size, String colour, int quantity) {
        return "{\"productId\": %s, \"size\": %s, \"colour\": %s, \"quantity\": %d}"
                .formatted(quoted(productId), quoted(size), quoted(colour), quantity);
    }

    ResultActions validate(String as, UUID id) throws Exception {
        return mockMvc.perform(post("/api/receptions/{id}/validation", id).with(role(as)));
    }

    ResultActions cancel(String as, UUID id) throws Exception {
        return mockMvc.perform(delete("/api/receptions/{id}", id).with(role(as)));
    }

    UUID lineId(ResultActions answer, int index) throws Exception {
        return idOf(answer.andExpect(status().isOk()), "$.lines[" + index + "].id");
    }

    ResultActions send(String as, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.with(role(as)).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    static String quoted(Object value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private UUID named(String path, String name) throws Exception {
        return idOf(send(MANAGER, post(path), "{\"name\": \"" + name + "\"}").andExpect(status().isCreated()), "$.id");
    }

    private static UUID idOf(ResultActions answer, String path) throws Exception {
        return UUID.fromString(JsonPath.read(answer.andReturn().getResponse().getContentAsString(), path));
    }
}
