package com.depottextile;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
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

    @Test
    void callWithoutTheRequiredRoleIsRefusedWithAnExplanation() throws Exception {
        mockMvc.perform(get("/api/products").with(role("CASHIER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Vous n'avez pas les droits pour cette action."));
    }

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
