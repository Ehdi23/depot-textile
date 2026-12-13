package com.depottextile.audit.controller;

import static com.depottextile.testsupport.ShopFixture.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.identity.LoginFailed;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.IllegalTransactionStateException;

/** Outside a test transaction: a refused login must still leave its line in the database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuditLoginIT {

    private static final String USERNAME = "aud.karim";
    private static final String UNKNOWN = "motdepasse-tape-par-erreur";
    private static final int CALLERS = 8;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ApplicationEventPublisher events;

    private final String password = UUID.randomUUID().toString();
    private final String pin = "%04d".formatted((int) (Math.random() * 10000));
    private UUID user;

    @BeforeEach
    void createAccount() throws Exception {
        jdbc.update("delete from audit_entry");
        String body = "{\"username\": \"%s\", \"displayName\": \"Karim\", \"role\": \"CASHIER\", "
                .formatted(USERNAME) + "\"password\": \"%s\", \"pin\": \"%s\"}".formatted(password, pin);
        user = UUID.fromString(JsonPath.read(mockMvc.perform(post("/api/users").with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id"));
    }

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from audit_entry");
        jdbc.update("delete from app_user");
        jdbc.update("delete from installation");
    }

    @Test
    void aLoginIsTracedWithItsModeAndItsAccount() throws Exception {
        logIn(USERNAME, password).andExpect(status().isOk());
        pinLogIn(USERNAME, pin).andExpect(status().isOk());

        assertThat(entries("LOGIN_SUCCEEDED")).extracting(entry -> entry.get("NEW_VALUE"))
                .containsExactly("PASSWORD", "PIN");
        assertThat(entries("LOGIN_SUCCEEDED")).allSatisfy(entry -> {
            assertThat(entry.get("USER_ID")).isEqualTo(user);
            assertThat(entry.get("SUBJECT_ID")).isEqualTo(user);
            assertThat(entry.get("SUBJECT_TYPE")).isEqualTo("USER");
        });
        assertThat(entries("LOGIN_FAILED")).isEmpty();
    }

    @Test
    void aRefusedLoginStillLeavesItsLine() throws Exception {
        String wrongPin = "0000".equals(pin) ? "1111" : "0000";
        logIn(USERNAME, "pas-le-bon").andExpect(status().isUnauthorized());
        pinLogIn(USERNAME, wrongPin).andExpect(status().isUnauthorized());

        assertThat(entries("LOGIN_FAILED")).extracting(entry -> entry.get("NEW_VALUE"))
                .containsExactly("PASSWORD", "PIN");
        assertThat(entries("LOGIN_FAILED")).allSatisfy(entry -> {
            assertThat(entry.get("SUBJECT_ID")).isEqualTo(user);
            assertThat(entry.get("USER_ID")).isNull();
        });
        assertThat(textsOfTheJournal()).doesNotContain("pas-le-bon").doesNotContain(wrongPin);
        assertThat(entries("LOGIN_SUCCEEDED")).isEmpty();
    }

    @Test
    void anAttemptOnAnUnknownOrDeactivatedAccountIsTracedWithoutTheTextThatWasTyped() throws Exception {
        logIn(UNKNOWN, "peu-importe").andExpect(status().isUnauthorized());
        pinLogIn(UNKNOWN, "7391").andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/users/{id}", user).with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"Karim\", \"role\": \"CASHIER\", \"active\": false}"))
                .andExpect(status().isOk());
        logIn(USERNAME, password).andExpect(status().isUnauthorized());

        List<Map<String, Object>> failures = entries("LOGIN_FAILED");
        assertThat(failures).hasSize(3);
        assertThat(failures.get(0).get("SUBJECT_ID")).isNull();
        assertThat(failures.get(0).get("USER_ID")).isNull();
        assertThat(failures).extracting(entry -> entry.get("NEW_VALUE")).containsExactly("PASSWORD", "PIN", "PASSWORD");
        assertThat(failures.get(2).get("SUBJECT_ID")).isEqualTo(user);
        assertThat(everyTextOfTheJournal()).doesNotContain(UNKNOWN).doesNotContain("peu-importe")
                .doesNotContain(password);
        assertThat(textsOfTheJournal()).doesNotContain("7391");
        mockMvc.perform(get("/api/audit-entries").param("action", "LOGIN_FAILED").param("sort", "occurredAt,asc")
                        .with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].userId").value(nullValue()))
                .andExpect(jsonPath("$.content[0].userDisplayName").value(nullValue()));
    }

    @Test
    void theFifthFailureIsTracedAsALockAndTheAttemptsThatFollowAsFailures() throws Exception {
        for (int attempt = 0; attempt < 5; attempt++) {
            logIn(USERNAME, "faux-" + attempt).andExpect(status().isUnauthorized());
        }
        logIn(USERNAME, password).andExpect(status().isTooManyRequests());
        pinLogIn(USERNAME, pin).andExpect(status().isTooManyRequests());

        Instant lockedUntil = jdbc.queryForObject("select locked_until from app_user where id = ?",
                OffsetDateTime.class, user).toInstant();
        assertThat(entries("ACCOUNT_LOCKED")).singleElement().satisfies(entry -> {
            assertThat(entry.get("SUBJECT_ID")).isEqualTo(user);
            assertThat(Instant.parse(entry.get("NEW_VALUE").toString()).truncatedTo(ChronoUnit.MILLIS))
                    .isEqualTo(lockedUntil.truncatedTo(ChronoUnit.MILLIS));
        });
        assertThat(entries("LOGIN_FAILED")).hasSize(7);
        assertThat(entries("ACTION_REFUSED")).isEmpty();
        assertThat(entries("AUTHENTICATION_REFUSED")).isEmpty();
        assertThat(entries("LOGIN_FAILED")).extracting(entry -> entry.get("NEW_VALUE"))
                .endsWith("PASSWORD", "PIN");
        assertThat(everyTextOfTheJournal()).doesNotContain(password).doesNotContain("faux-");
        assertThat(textsOfTheJournal()).doesNotContain(pin);
        assertThat(entries("LOGIN_SUCCEEDED")).isEmpty();
    }

    @Test
    void noPasswordOrPinEverReachesTheJournal() throws Exception {
        logIn(USERNAME, password).andExpect(status().isOk());
        logIn(USERNAME, "secret-faux-9f3").andExpect(status().isUnauthorized());
        pinLogIn(USERNAME, pin).andExpect(status().isOk());

        assertThat(everyTextOfTheJournal()).doesNotContain(password).doesNotContain("secret-faux-9f3");
        assertThat(jdbc.queryForList("select old_value, new_value, reason from audit_entry").toString())
                .doesNotContain(pin);
        assertThat(jdbc.queryForObject("select count(*) from audit_entry", Integer.class)).isEqualTo(4);
    }

    @Test
    void theFirstAdministratorIsTracedAsItsOwnAuthor() throws Exception {
        jdbc.update("delete from audit_entry");
        jdbc.update("delete from app_user");
        String admin = JsonPath.read(mockMvc.perform(post("/api/auth/setup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"aud.admin\", \"displayName\": \"Admin\", \"password\": \"%s\"}"
                                .formatted(password)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");

        assertThat(entries("FIRST_ADMINISTRATOR_CREATED")).singleElement().satisfies(entry -> {
            assertThat(entry.get("USER_ID")).isEqualTo(UUID.fromString(admin));
            assertThat(entry.get("SUBJECT_ID")).isEqualTo(UUID.fromString(admin));
        });
    }

    @Test
    void anEventPublishedOutsideATransactionIsRefusedInsteadOfBeingTracedOnItsOwn() {
        assertThatThrownBy(() -> events.publishEvent(new LoginFailed(user, false)))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(entries("LOGIN_FAILED")).isEmpty();
    }

    @Test
    void theJournalShowsTheNameOfTheAuthor() throws Exception {
        logIn(USERNAME, password).andExpect(status().isOk());

        mockMvc.perform(get("/api/audit-entries").param("action", "LOGIN_SUCCEEDED").with(role("MANAGER")))
                .andExpect(jsonPath("$.content[0].userDisplayName").value("Karim"))
                .andExpect(jsonPath("$.content[0].userId").value(user.toString()));
        mockMvc.perform(get("/api/audit-entries").param("action", "USER_CREATED").with(role("MANAGER")))
                .andExpect(jsonPath("$.content[0].userDisplayName").isEmpty());
    }

    @RepeatedTest(3)
    void wrongPasswordsSentAtTheSameInstantAreAllCountedAndTraced() throws Exception {
        ExecutorService callers = Executors.newFixedThreadPool(CALLERS);
        CountDownLatch together = new CountDownLatch(1);
        List<Future<Integer>> answers = new ArrayList<>();
        for (int caller = 0; caller < CALLERS; caller++) {
            String guess = "faux-" + caller;
            answers.add(callers.submit(() -> {
                together.await();
                return logIn(USERNAME, guess).andReturn().getResponse().getStatus();
            }));
        }
        together.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> answer : answers) {
            statuses.add(answer.get(60, TimeUnit.SECONDS));
        }
        callers.shutdown();

        assertThat(statuses).filteredOn(status -> status == 401).hasSize(5);
        assertThat(statuses).filteredOn(status -> status == 429).hasSize(CALLERS - 5);
        assertThat(entries("LOGIN_FAILED")).hasSize(CALLERS);
        assertThat(entries("ACCOUNT_LOCKED")).hasSize(1);
        logIn(USERNAME, password).andExpect(status().isTooManyRequests());
    }

    @Test
    void theFailedAttemptsOnAnAccountAreFoundByThatAccount() throws Exception {
        logIn(USERNAME, "pas-le-bon").andExpect(status().isUnauthorized());
        logIn(UNKNOWN, "peu-importe").andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/audit-entries").param("subjectId", user.toString()).with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].action").value("LOGIN_FAILED"))
                .andExpect(jsonPath("$.content[1].action").value("USER_CREATED"));
        mockMvc.perform(get("/api/audit-entries").param("subjectId", UUID.randomUUID().toString())
                        .with(role("MANAGER")))
                .andExpect(jsonPath("$.page.totalElements").value(0));
    }

    @Test
    void anInvalidFilterIsRefusedInFrenchWithoutNamingTheCode() throws Exception {
        for (String[] filter : new String[][] {{"action", "NOPE"}, {"userId", "abc"}, {"from", "hier"}}) {
            String body = mockMvc.perform(get("/api/audit-entries").param(filter[0], filter[1])
                            .with(role("MANAGER")))
                    .andExpect(status().isBadRequest())
                    .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            assertThat(body).contains("La valeur « %s » n'est pas valide pour « %s ».".formatted(filter[1], filter[0]))
                    .doesNotContain("java.").doesNotContain("depottextile").doesNotContain("Failed");
        }
    }

    private ResultActions logIn(String username, String secret) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\": \"%s\", \"password\": \"%s\"}".formatted(username, secret)));
    }

    private ResultActions pinLogIn(String username, String secret) throws Exception {
        return mockMvc.perform(post("/api/auth/pin-login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\": \"%s\", \"pin\": \"%s\"}".formatted(username, secret)));
    }

    private List<Map<String, Object>> entries(String action) {
        return jdbc.queryForList("select * from audit_entry where action = ? order by occurred_at, id", action);
    }

    private String textsOfTheJournal() {
        return jdbc.queryForList("select old_value, new_value, reason from audit_entry where action <> ?",
                "ACCOUNT_LOCKED").toString();
    }

    private String everyTextOfTheJournal() {
        return jdbc.queryForList("select * from audit_entry").toString();
    }
}
