package com.depottextile.identity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.identity.Role;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.repository.AppUserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class AuthApiIT {

    private static final String PASSWORD = "caisse-2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void setsUpTheFirstAdministratorOnlyOnce() throws Exception {
        String body = "{\"username\": \" Gerant \", \"displayName\": \"Le gérant\", \"password\": \""
                + PASSWORD + "\"}";

        post("/api/auth/setup", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("gerant"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        post("/api/auth/setup", body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'installation a déjà un administrateur."));

        AppUser admin = users.findByUsername("gerant").orElseThrow();
        assertThat(admin.getPasswordHash()).doesNotContain(PASSWORD).startsWith("{bcrypt}");
    }

    @Test
    void firstAdministratorLogsInWithThePasswordChosenAtSetup() throws Exception {
        post("/api/auth/setup", "{\"username\": \"gerant\", \"displayName\": \"Le gérant\", \"password\": \""
                + PASSWORD + "\"}")
                .andExpect(status().isCreated());

        users.flush();
        String hash = users.findByUsername("gerant").orElseThrow().getPasswordHash();
        assertThat(hash).doesNotContain(PASSWORD).startsWith("{bcrypt}");
        login("gerant", PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"));
        login("gerant", hash).andExpect(status().isUnauthorized());
    }

    @Test
    void logsInAndUsesTheTokenOnTheApi() throws Exception {
        save("amina", Role.ADMIN);

        String response = login("Amina", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.username").value("amina"))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(response, "$.accessToken");
        Instant expiresAt = Instant.parse(JsonPath.read(response, "$.expiresAt"));

        assertThat(expiresAt).isCloseTo(Instant.now().plus(Duration.ofHours(12)), within(1, ChronoUnit.MINUTES));
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("amina"))
                .andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void tokenOfCashierDoesNotOpenUserManagement() throws Exception {
        save("karim", Role.CASHIER);
        String token = JsonPath.read(
                login("karim", PASSWORD).andReturn().getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsWrongPasswordAndUnknownUserWithTheSameMessage() throws Exception {
        save("amina", Role.ADMIN);

        login("amina", "mauvais-mot").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Identifiant ou mot de passe incorrect."));
        login("inconnu", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Identifiant ou mot de passe incorrect."));
    }

    @Test
    void locksTheAccountAfterFiveFailures() throws Exception {
        save("amina", Role.ADMIN);
        for (int attempt = 0; attempt < 5; attempt++) {
            login("amina", "mauvais-mot").andExpect(status().isUnauthorized());
        }

        login("amina", PASSWORD).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value("Trop de tentatives. Réessayez dans quelques minutes."));
    }

    @Test
    void deactivatedUserCannotLogIn() throws Exception {
        save("amina", Role.ADMIN).setActive(false);

        login("amina", PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void cashierLogsInWithPin() throws Exception {
        save("karim", Role.CASHIER).changePinHash(passwordEncoder.encode("4321"));

        post("/api/auth/pin-login", "{\"username\": \"karim\", \"pin\": \"4321\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
        post("/api/auth/pin-login", "{\"username\": \"karim\", \"pin\": \"0000\"}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void userWithoutPinCannotLogInWithPin() throws Exception {
        save("amina", Role.ADMIN);

        post("/api/auth/pin-login", "{\"username\": \"amina\", \"pin\": \"4321\"}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void identityOfCallerRequiresToken() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenOfAUserThatNoLongerExistsFindsNobody() throws Exception {
        mockMvc.perform(get("/api/auth/me").with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Utilisateur introuvable."));
    }

    @Test
    void successfulLoginForgetsTheFailuresBeforeIt() throws Exception {
        save("amina", Role.ADMIN);
        for (int round = 0; round < 2; round++) {
            for (int attempt = 0; attempt < 4; attempt++) {
                login("amina", "mauvais-mot").andExpect(status().isUnauthorized());
            }
            login("amina", PASSWORD).andExpect(status().isOk());
        }

        assertThat(users.findByUsername("amina").orElseThrow().getFailedLogins()).isZero();
    }

    private AppUser save(String username, Role role) {
        return users.saveAndFlush(new AppUser(username, username, passwordEncoder.encode(PASSWORD), role));
    }

    private ResultActions login(String username, String password) throws Exception {
        return post("/api/auth/login",
                "{\"username\": \"" + username + "\", \"password\": \"" + password + "\"}");
    }

    private ResultActions post(String path, String body) throws Exception {
        return mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                        .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
