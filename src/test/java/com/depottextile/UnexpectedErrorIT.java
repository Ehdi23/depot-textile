package com.depottextile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.catalog.service.CategoryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@ActiveProfiles("local")
class UnexpectedErrorIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private CategoryService categories;

    @Test
    void aFailureNobodyForesawIsAnsweredInFrenchWithoutItsCause(CapturedOutput log) throws Exception {
        when(categories.list(any())).thenThrow(new IllegalStateException("table CATEGORY is on fire"));

        mockMvc.perform(get("/api/categories").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CASHIER"))))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Une erreur inattendue est survenue. Réessayez."))
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(content().string(not(containsString("fire"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));

        assertThat(log.getOut()).contains("IllegalStateException: table CATEGORY is on fire");
        assertThat(jdbc.queryForList("select action, new_value, reason from audit_entry where action = ?",
                "ACTION_FAILED")).singleElement().satisfies(line -> {
                    assertThat(line.get("NEW_VALUE")).isEqualTo("500 GET /api/categories");
                    assertThat(line.get("REASON")).isEqualTo("error.unexpected");
                });
        assertThat(jdbc.queryForList("select * from audit_entry").toString()).doesNotContain("fire");
    }

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from audit_entry");
    }

    @Test
    void aMisuseOfTheDatabaseBlamedOnSortOrPageStillLeavesItsCauseInTheLog(CapturedOutput log) throws Exception {
        when(categories.list(any())).thenThrow(new InvalidDataAccessApiUsageException("table CATEGORY is on fire"));

        mockMvc.perform(get("/api/categories").param("page", "0")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CASHIER"))))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("fire"))));

        assertThat(log.getOut()).contains("InvalidDataAccessApiUsageException: table CATEGORY is on fire");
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
