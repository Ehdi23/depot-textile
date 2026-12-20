package com.depottextile.inventory.controller;

import static com.depottextile.inventory.controller.ReceptionCalls.MANAGER;
import static com.depottextile.inventory.controller.ReceptionCalls.invoiceLine;
import static com.depottextile.inventory.controller.ReceptionCalls.newArticle;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.inventory.ReceptionValidated;
import com.depottextile.testsupport.ShopFixture;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** A validation is one transaction: when its last step fails, the articles and the stock go with it. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import(ReceptionValidationFailureIT.FailingLastStep.class)
class ReceptionValidationFailureIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID store;
    private UUID brand;

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from audit_entry");
        jdbc.update("delete from reception_part");
        jdbc.update("delete from reception_line where brand_id = ?", brand);
        jdbc.update("delete from reception where store_id = ?", store);
        jdbc.update("delete from brand where id = ?", brand);
        jdbc.update("delete from store where id = ?", store);
    }

    @Test
    void aValidationWhoseLastStepFailsLeavesNoArticleNoStockAndTheDraft() throws Exception {
        ReceptionCalls calls = new ReceptionCalls(mockMvc);
        store = new ShopFixture(mockMvc).store("RCPT2");
        brand = calls.brand("Marque de la panne");
        UUID reception = calls.created(store, "Arrivage");
        UUID line = calls.lineId(
                calls.invoice(MANAGER, reception, invoiceLine("T-SHIRTS", brand, null, 24, "850.00")), 0);
        calls.sort(reception, line, null, newArticle("Polo", "M", null, "2000.00", 10),
                newArticle("Polo", "L", null, "2000.00", 14)).andExpect(status().isOk());

        calls.validate(MANAGER, reception).andExpect(status().isInternalServerError());

        assertThat(count("product where brand_id = ?", brand)).isZero();
        assertThat(count("stock_movement where store_id = ?", store)).isZero();
        assertThat(count("stock_level where store_id = ?", store)).isZero();
        assertThat(count("audit_entry where action = 'RECEPTION_VALIDATED' and subject_id = ?", reception)).isZero();
        assertThat(count("audit_entry where action = 'ACTION_FAILED' and new_value like ?", "500 POST %"))
                .isEqualTo(1);
        calls.read(MANAGER, reception).andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.validatedAt").doesNotExist())
                .andExpect(jsonPath("$.lines[0].parts.length()").value(2));
    }

    private int count(String tableAndCondition, Object argument) {
        return jdbc.queryForObject("select count(*) from " + tableAndCondition, Integer.class, argument);
    }

    @TestConfiguration
    static class FailingLastStep {

        @EventListener
        void on(ReceptionValidated event) {
            throw new IllegalStateException("the last step of the validation fails");
        }
    }
}
