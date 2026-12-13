package com.depottextile;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ApiErrorsIT {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void sortingOnAnUnknownFieldIsABadRequestNotAServerError() throws Exception {
        mockMvc.perform(get("/api/products").param("sort", "string").with(role("MANAGER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Tri impossible : le champ « string » n'existe pas."));
    }

    @Test
    void malformedIdentifierNamesTheParameterAndItsValue() throws Exception {
        mockMvc.perform(get("/api/products/{id}", "abc").with(role("MANAGER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La valeur « abc » n'est pas valide pour « id »."));
    }

    @Test
    void unreadableBodyAndMissingParameterAreExplainedInFrench() throws Exception {
        mockMvc.perform(post("/api/stores").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail")
                        .value("La demande est illisible : vérifiez le format et les valeurs des champs."));
        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"u1\", \"displayName\": \"U\", \"role\": \"BOSS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail")
                        .value("La demande est illisible : vérifiez le format et les valeurs des champs."));
        mockMvc.perform(get("/api/sales/held").with(role("CASHIER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le paramètre « storeId » est obligatoire."));
    }

    @Test
    void callWithoutTokenIsRefusedWithAnExplanation() throws Exception {
        mockMvc.perform(get("/api/products"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail")
                        .value("Authentification requise : connectez-vous et envoyez votre jeton."));
    }

    @ParameterizedTest
    @CsvSource({"POST,/api/products", "PUT,/api/stores/10000000-0000-0000-0000-000000000001",
        "DELETE,/api/sales/10000000-0000-0000-0000-000000000001"})
    void writeWithoutTokenIsAskedToLogInNotToldItsRoleIsTooLow(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(jsonPath("$.detail")
                        .value("Authentification requise : connectez-vous et envoyez votre jeton."));
    }

    @Test
    void callWithAnInvalidTokenIsRefusedWithAnExplanation() throws Exception {
        mockMvc.perform(get("/api/products").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail")
                        .value("Authentification requise : connectez-vous et envoyez votre jeton."));
    }

    @Test
    void callWithoutTheRequiredRoleIsRefusedWithAnExplanation() throws Exception {
        mockMvc.perform(get("/api/products").with(role("CASHIER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Vous n'avez pas les droits pour cette action."));
    }

    @Test
    void anAddressThatDoesNotExistIsExplainedInFrench() throws Exception {
        mockMvc.perform(get("/api/nowhere").with(role("ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Cette adresse n'existe pas."));
    }

    @Test
    void aMethodTheAddressDoesNotAcceptIsExplainedInFrench() throws Exception {
        mockMvc.perform(request(HttpMethod.DELETE, "/api/stores").with(role("ADMIN")))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.detail").value("La méthode DELETE n'est pas acceptée à cette adresse."));
    }

    @Test
    void aBodyThatIsNotJsonIsExplainedInFrench() throws Exception {
        mockMvc.perform(post("/api/stores").with(role("ADMIN")).contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.detail").value("Ce format n'est pas accepté : envoyez du JSON."));
    }

    @Test
    void anAnswerAskedInAnotherFormatThanJsonIsExplainedInFrench() throws Exception {
        mockMvc.perform(get("/api/stores").accept(MediaType.TEXT_PLAIN).with(role("ADMIN")))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.detail").value("Cette réponse n'existe qu'en JSON."));
    }

    @ParameterizedTest
    @CsvSource({"/api/products,sort,<script>alert(1)</script>", "/api/users,page,2147483647",
        "/api/stock/movements,sort,quantity;drop"})
    void sortOrPageThatCannotBeAppliedIsABadRequestNotAServerError(String path, String name, String value)
            throws Exception {
        mockMvc.perform(get(path).param(name, value).param("size", "2000").with(role("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail")
                        .value("Tri ou pagination impossible : vérifiez les paramètres « sort » et « page »."));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "/api/stock/corrections|{\"variantId\": \"60000000-0000-0000-0000-000000000001\", "
                + "\"storeId\": \"10000000-0000-0000-0000-000000000001\", \"countedQuantity\": 1.9, "
                + "\"reason\": \"Inventaire\"}",
        "/api/sales/10000000-0000-0000-0000-000000000001/lines|"
                + "{\"requestId\": \"70000000-0000-0000-0000-000000000001\", "
                + "\"scan\": \"6130000000017\", \"quantity\": 1.5}",
        "/api/products|{\"name\": \"T-shirt\", \"purchasePrice\": 800, \"salePrice\": 1500, "
                + "\"alertThreshold\": 2.5}"})
    void aQuantityWithDecimalsIsRefusedNotTruncated(String path, String body) throws Exception {
        mockMvc.perform(post(path).with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail")
                        .value("La demande est illisible : vérifiez le format et les valeurs des champs."));
    }

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
