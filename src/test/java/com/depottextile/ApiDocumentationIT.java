package com.depottextile;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ApiDocumentationIT {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void documentationLetsTheReaderSendTheirToken() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("depot-textile API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearer.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearer.scheme").value("bearer"))
                .andExpect(jsonPath("$.security[0].bearer").exists())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.security").value(empty()))
                .andExpect(jsonPath("$.paths['/api/auth/setup'].post.security").value(empty()))
                .andExpect(jsonPath("$.paths['/api/auth/pin-login'].post.security").value(empty()))
                .andExpect(jsonPath("$.paths['/api/auth/me'].get.security").doesNotExist());
    }

    @Test
    void sectionsFollowTheOrderInWhichAShopIsSetUpAndUsed() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.tags[*].name").value(contains("Authentication", "User", "Store",
                        "Category", "Brand", "Product", "Variant lookup", "Stock", "Sale")));
    }

    @Test
    void operationsDocumentTheirRefusals() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/products'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/products'].post.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/products'].post.responses['403']").exists())
                .andExpect(jsonPath("$.paths['/api/products'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/products/{id}'].get.responses['404']"
                        + ".content['application/problem+json'].schema['$ref']")
                        .value("#/components/schemas/ProblemDetail"))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['403']").doesNotExist());
    }

    @Test
    void requestBodiesCarryAnExampleThatCanBeSentAsIs() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.components.schemas.ProductRequest.example.name").value("T-shirt coton"))
                .andExpect(jsonPath("$.components.schemas.ProductRequest.example.categoryId").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.PaymentRequest.example.cashReceived").value(2000))
                .andExpect(jsonPath("$.components.schemas.LineRequest.example.scan").isNotEmpty())
                .andExpect(jsonPath("$.components.schemas.LoginRequest.example.username").value("admin"));
    }
}
