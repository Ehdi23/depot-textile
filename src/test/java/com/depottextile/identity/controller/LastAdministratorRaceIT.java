package com.depottextile.identity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.depottextile.identity.Role;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.repository.AppUserRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Two administrators who remove each other at the same instant must not leave the shop without one. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class LastAdministratorRaceIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository users;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from app_user");
        jdbc.update("delete from audit_entry");
    }

    @RepeatedTest(5)
    void twoAdministratorsDeactivatingEachOtherAtOnceLeaveOneActive() throws Exception {
        oneAdministratorRemainsWhenEachSends(
                "{\"displayName\": \"A\", \"role\": \"ADMIN\", \"active\": false}");
    }

    @RepeatedTest(5)
    void twoAdministratorsDemotingEachOtherAtOnceLeaveOneAdministrator() throws Exception {
        oneAdministratorRemainsWhenEachSends(
                "{\"displayName\": \"A\", \"role\": \"MANAGER\", \"active\": true}");
    }

    private void oneAdministratorRemainsWhenEachSends(String change) throws Exception {
        UUID first = save("race.first");
        UUID second = save("race.second");
        ExecutorService callers = Executors.newFixedThreadPool(2);
        CountDownLatch together = new CountDownLatch(1);
        Future<Integer> firstAnswer = callers.submit(() -> change(first, second, change, together));
        Future<Integer> secondAnswer = callers.submit(() -> change(second, first, change, together));
        together.countDown();
        List<Integer> statuses =
                List.of(firstAnswer.get(30, TimeUnit.SECONDS), secondAnswer.get(30, TimeUnit.SECONDS));
        callers.shutdown();

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(users.countByRoleAndActiveTrue(Role.ADMIN)).isEqualTo(1);
    }

    private int change(UUID caller, UUID target, String change, CountDownLatch together) throws Exception {
        together.await();
        return mockMvc.perform(put("/api/users/{id}", target)
                        .with(jwt().jwt(token -> token.subject(caller.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON).content(change))
                .andReturn().getResponse().getStatus();
    }

    private UUID save(String username) {
        return users.saveAndFlush(new AppUser(username, username, "{noop}unused", Role.ADMIN)).getId();
    }
}
