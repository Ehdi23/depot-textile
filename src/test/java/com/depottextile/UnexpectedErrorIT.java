package com.depottextile;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.catalog.service.CategoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class UnexpectedErrorIT {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CategoryService categories;

    @Test
    void aFailureNobodyForesawIsAnsweredInFrenchWithoutItsCause() throws Exception {
        when(categories.list(any())).thenThrow(new IllegalStateException("table CATEGORY is on fire"));

        mockMvc.perform(get("/api/categories").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CASHIER"))))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Une erreur inattendue est survenue. Réessayez."))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("fire"))));
    }

    @Test
    void aWriteTheDatabaseRefusesIsAConflictNotAServerError() throws Exception {
        when(categories.list(any())).thenThrow(new DataIntegrityViolationException("Unique index UK_CATEGORY_NAME"));

        mockMvc.perform(get("/api/categories").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CASHIER"))))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail")
                        .value("Cette opération entre en conflit avec des données existantes."));
    }

    @Test
    void aMisuseOfTheDatabaseThatNoSortOrPageExplainsIsAServerErrorWithoutItsCause() throws Exception {
        when(categories.list(any())).thenThrow(new InvalidDataAccessApiUsageException("table CATEGORY is on fire"));

        mockMvc.perform(get("/api/categories").param("size", "5")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CASHIER"))))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Une erreur inattendue est survenue. Réessayez."));
    }
}
