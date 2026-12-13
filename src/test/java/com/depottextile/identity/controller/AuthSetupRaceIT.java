package com.depottextile.identity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.identity.Role;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.repository.AppUserRepository;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Setup is open to anyone on the shop network: two calls at the same instant must not both win. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuthSetupRaceIT {

    private static final int CALLERS = 8;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AppUserRepository users;

    @AfterEach
    void leaveTheSharedDatabaseEmpty() {
        jdbc.update("delete from app_user");
        jdbc.update("delete from installation");
        jdbc.update("delete from audit_entry");
    }

    @RepeatedTest(3)
    void setupCalledByManyAtOnceCreatesASingleAdministrator() throws Exception {
        ExecutorService callers = Executors.newFixedThreadPool(CALLERS);
        CountDownLatch together = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> answers = new ArrayList<>();
        for (int caller = 0; caller < CALLERS; caller++) {
            String body = "{\"username\": \"admin%d\", \"displayName\": \"A\", \"password\": \"%s\"}"
                    .formatted(caller, UUID.randomUUID());
            answers.add(callers.submit(() -> {
                together.await();
                return mockMvc.perform(post("/api/auth/setup").contentType(MediaType.APPLICATION_JSON).content(body))
                        .andReturn().getResponse();
            }));
        }
        together.countDown();
        List<Integer> statuses = new ArrayList<>();
        List<String> refusals = new ArrayList<>();
        for (Future<MockHttpServletResponse> answer : answers) {
            MockHttpServletResponse response = answer.get(30, TimeUnit.SECONDS);
            statuses.add(response.getStatus());
            if (response.getStatus() != 201) {
                refusals.add(response.getContentAsString(StandardCharsets.UTF_8));
            }
        }
        callers.shutdown();

        assertThat(statuses).filteredOn(status -> status == 201).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(CALLERS - 1);
        assertThat(refusals).hasSize(CALLERS - 1).allSatisfy(refusal ->
                assertThat(refusal).contains("L'installation a déjà un administrateur."));
        assertThat(jdbc.queryForObject("select count(*) from app_user", Integer.class)).isEqualTo(1);
    }

    @Test
    void setupIsRefusedOnAShopThatHadItsAdministratorBeforeTheInstallationRowExisted() throws Exception {
        users.saveAndFlush(new AppUser("ancien", "Ancien", "{noop}x", Role.ADMIN));

        mockMvc.perform(post("/api/auth/setup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"intrus\", \"displayName\": \"I\", \"password\": \"%s\"}"
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'installation a déjà un administrateur."));

        assertThat(jdbc.queryForObject("select count(*) from app_user", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from installation", Integer.class)).isZero();
    }
}
