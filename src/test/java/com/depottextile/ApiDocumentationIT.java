package com.depottextile;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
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
                        "Category", "Brand", "Product", "Variant lookup", "Stock", "Reception", "Cash session", "Sale",
                        "Audit journal")));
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
    void requestBodiesCarryAnExample() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.components.schemas.ProductRequest.example.name").value("T-shirt coton"))
                .andExpect(jsonPath("$.components.schemas.ProductRequest.example.categoryId").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.PaymentRequest.example.cashReceived").value(2000))
                .andExpect(jsonPath("$.components.schemas.LineRequest.example.scan").isNotEmpty())
                .andExpect(jsonPath("$.components.schemas.LoginRequest.example.username").value("admin"));
    }

    @Test
    void documentationSaysHowToLogInAndDescribesARefusal() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.info.description").value(containsString("POST /api/auth/login")))
                .andExpect(jsonPath("$.info.description").value(containsString("accessToken")))
                .andExpect(jsonPath("$.components.securitySchemes.bearer.bearerFormat").value("JWT"))
                .andExpect(jsonPath("$.components.schemas.ProblemDetail.properties.title").exists())
                .andExpect(jsonPath("$.components.schemas.ProblemDetail.properties.status").exists())
                .andExpect(jsonPath("$.components.schemas.ProblemDetail.properties.detail").exists())
                .andExpect(jsonPath("$.components.schemas.ProblemDetail.properties.errors").exists());
    }

    @Test
    void anOperationOnlyDocumentsTheRefusalsItCanAnswer() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/auth/me'].get.responses['400']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/auth/me'].get.responses['404']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/products'].get.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/products'].get.responses['404']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/products'].get.responses['409']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/products'].get.responses['422']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/products'].post.responses['422']").exists())
                .andExpect(jsonPath("$.paths['/api/products/{id}'].put.responses['404']").exists())
                .andExpect(jsonPath("$.paths['/api/products/{id}'].put.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/products/{id}'].put.responses['422']").exists())
                .andExpect(jsonPath("$.paths['/api/categories/{id}'].delete.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/categories/{id}'].delete.responses['422']").doesNotExist());
    }

    @Test
    void loginDocumentsItsOwnRefusalsNotTheOnesOfAProtectedOperation() throws Exception {
        String problem = ".content['application/problem+json'].schema['$ref']";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/products'].get.responses['401'].description")
                        .value(containsString("token")))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['200'].content..['$ref']")
                        .value(contains("#/components/schemas/TokenResponse")))
                .andExpect(jsonPath("$.paths['/api/auth/pin-login'].post.responses['200'].content..['$ref']")
                        .value(contains("#/components/schemas/TokenResponse")))
                .andExpect(jsonPath("$.paths['/api/auth/setup'].post.responses['201'].content..['$ref']")
                        .value(contains("#/components/schemas/UserResponse")))
                .andExpect(jsonPath("$.paths['/api/sales/{id}/payment'].post.responses['200'].content..['$ref']")
                        .value(contains("#/components/schemas/SaleResponse")))
                .andExpect(jsonPath("$.paths['/api/sales/{id}/receipt'].get.responses['200'].content..['$ref']")
                        .value(contains("#/components/schemas/ReceiptResponse")))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['401'].description")
                        .value(containsString("wrong")))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['401']" + problem)
                        .value("#/components/schemas/ProblemDetail"))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['429']" + problem)
                        .value("#/components/schemas/ProblemDetail"))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['409']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['422']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/auth/pin-login'].post.responses['429']").exists())
                .andExpect(jsonPath("$.paths['/api/auth/setup'].post.responses['401']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/auth/setup'].post.responses['409'].description")
                        .value(containsString("already")))
                .andExpect(jsonPath("$.paths['/api/sales/{id}/payment'].post.responses['409'].description")
                        .value(containsString("stock")))
                .andExpect(jsonPath("$.paths['/api/sales/{id}/receipt'].get.responses['409']" + problem)
                        .value("#/components/schemas/ProblemDetail"));
    }

    @Test
    void swaggerKeepsTheTokenAndOpensReadyToTry() throws Exception {
        mockMvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.persistAuthorization").value(true))
                .andExpect(jsonPath("$.tryItOutEnabled").value(true))
                .andExpect(jsonPath("$.displayRequestDuration").value(true))
                .andExpect(jsonPath("$.docExpansion").value("none"));
    }

    @Test
    void documentIsAlsoPublicAsYaml() throws Exception {
        mockMvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isOk());
    }
}
