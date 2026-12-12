package com.depottextile.identity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.identity.Role;
import com.depottextile.identity.UserDirectory;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.repository.AppUserRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class UserApiIT {

    private static final String KARIM = """
            {"username": "Karim", "displayName": "Karim B.", "role": "CASHIER", "password": "caisse-2026"%s}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserDirectory directory;

    @Test
    void administratorCreatesAndListsUsers() throws Exception {
        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(KARIM.formatted(", \"pin\": \"4321\"")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("karim"))
                .andExpect(jsonPath("$.role").value("CASHIER"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.hasPin").value(true))
                .andExpect(jsonPath("$.pinHash").doesNotExist());

        mockMvc.perform(get("/api/users").with(role("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].username").value("karim"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
        AppUser karim = users.findByUsername("karim").orElseThrow();
        assertThat(karim.getPinHash()).doesNotContain("4321");
        assertThat(passwordEncoder.matches("4321", karim.getPinHash())).isTrue();
    }

    @Test
    void createdUserHasHashedPasswordAndPinAndLogsInWithThem() throws Exception {
        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(KARIM.formatted(", \"pin\": \"4321\"")))
                .andExpect(status().isCreated());

        users.flush();
        AppUser karim = users.findByUsername("karim").orElseThrow();
        assertThat(karim.getPasswordHash()).doesNotContain("caisse-2026").startsWith("{bcrypt}");
        assertThat(karim.getPinHash()).doesNotContain("4321").startsWith("{bcrypt}");
        logIn("login", "password", "caisse-2026").andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.username").value("karim"));
        logIn("pin-login", "pin", "4321").andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
        logIn("login", "password", karim.getPasswordHash()).andExpect(status().isUnauthorized());
    }

    @Test
    void refusesAPasswordLongerThanWhatCanBeHashed() throws Exception {
        String user = "{\"username\": \"long\", \"displayName\": \"L\", \"role\": \"CASHIER\", \"password\": \"%s\"}";
        AppUser karim = save("karim", Role.CASHIER);

        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(user.formatted("p".repeat(73))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("Le mot de passe est trop long (72 octets au plus)."));
        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(user.formatted("é".repeat(37))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/users/{id}/password", karim.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\": \"%s\"}".formatted("p".repeat(90))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/auth/setup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"a\", \"displayName\": \"A\", \"password\": \"%s\"}"
                                .formatted("p".repeat(73))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(user.formatted("p".repeat(72))))
                .andExpect(status().isCreated());
    }

    @Test
    void acceptsAnAccentedPasswordOfExactlyWhatCanBeHashed() throws Exception {
        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"accent\", \"displayName\": \"A\", \"role\": \"CASHIER\", "
                                + "\"password\": \"%s\"}".formatted("é".repeat(36))))
                .andExpect(status().isCreated());
    }

    @Test
    void refusesAMissingPasswordAsAnInvalidRequestNotAServerError() throws Exception {
        AppUser karim = save("karim", Role.CASHIER);
        String missing = "ne doit pas être vide";

        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"sans\", \"displayName\": \"S\", \"role\": \"CASHIER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value(missing));
        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"sans\", \"displayName\": \"S\", \"role\": \"CASHIER\", "
                                + "\"password\": null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value(missing));
        mockMvc.perform(put("/api/users/{id}/password", karim.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value(missing));
        mockMvc.perform(post("/api/auth/setup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"a\", \"displayName\": \"A\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value(missing));
    }

    @Test
    void managerCannotManageUsers() throws Exception {
        mockMvc.perform(get("/api/users").with(role("MANAGER"))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/users").with(role("MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content(KARIM.formatted("")))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsUsernameAlreadyUsed() throws Exception {
        save("karim", Role.CASHIER);

        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(KARIM.formatted("")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'identifiant « karim » est déjà utilisé."));
    }

    @Test
    void rejectsShortPasswordAndPinThatIsNotDigits() throws Exception {
        mockMvc.perform(post("/api/users").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "karim", "displayName": "Karim", "role": "CASHIER",
                                 "password": "court", "pin": "abcd"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").isNotEmpty())
                .andExpect(jsonPath("$.errors.pin").isNotEmpty());
    }

    @Test
    void changesRoleNameAndActivity() throws Exception {
        save("amina", Role.ADMIN);
        AppUser karim = save("karim", Role.CASHIER);

        mockMvc.perform(put("/api/users/{id}", karim.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"Karim B.\", \"role\": \"MANAGER\", \"active\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Karim B."))
                .andExpect(jsonPath("$.role").value("MANAGER"))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void refusesToRemoveTheLastActiveAdministrator() throws Exception {
        AppUser amina = save("amina", Role.ADMIN);

        mockMvc.perform(put("/api/users/{id}", amina.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"Amina\", \"role\": \"MANAGER\", \"active\": true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'installation doit garder au moins un administrateur actif."));
    }

    @Test
    void changesPasswordAndPin() throws Exception {
        AppUser karim = save("karim", Role.CASHIER);

        mockMvc.perform(put("/api/users/{id}/password", karim.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\": \"nouveau-2026\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(put("/api/users/{id}/pin", karim.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pin\": \"9876\"}"))
                .andExpect(status().isNoContent());

        assertThat(passwordEncoder.matches("nouveau-2026", karim.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches("9876", karim.getPinHash())).isTrue();
    }

    @Test
    void changedPasswordAndPinAreHashedAndReplaceTheOldOnesAtLogin() throws Exception {
        AppUser karim = save("karim", Role.CASHIER);
        karim.changePinHash(passwordEncoder.encode("4321"));

        mockMvc.perform(put("/api/users/{id}/password", karim.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\": \"nouveau-2026\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(put("/api/users/{id}/pin", karim.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pin\": \"9876\"}"))
                .andExpect(status().isNoContent());

        users.flush();
        assertThat(karim.getPasswordHash()).doesNotContain("nouveau-2026").startsWith("{bcrypt}");
        assertThat(karim.getPinHash()).doesNotContain("9876").startsWith("{bcrypt}");
        logIn("login", "password", "nouveau-2026").andExpect(status().isOk());
        logIn("pin-login", "pin", "9876").andExpect(status().isOk());
        logIn("login", "password", "caisse-2026").andExpect(status().isUnauthorized());
        logIn("pin-login", "pin", "4321").andExpect(status().isUnauthorized());
    }

    @Test
    void managerCannotChangeAUserOrItsPasswordOrPin() throws Exception {
        AppUser karim = save("karim", Role.CASHIER);
        String oldHash = karim.getPasswordHash();

        mockMvc.perform(put("/api/users/{id}", karim.getId()).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"Karim\", \"role\": \"ADMIN\", \"active\": true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/users/{id}/password", karim.getId()).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\": \"nouveau-2026\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/users/{id}/pin", karim.getId()).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pin\": \"9876\"}"))
                .andExpect(status().isForbidden());

        assertThat(karim.getRole()).isEqualTo(Role.CASHIER);
        assertThat(karim.getPasswordHash()).isEqualTo(oldHash);
        assertThat(karim.getPinHash()).isNull();
    }

    @Test
    void refusesToDeactivateTheLastActiveAdministrator() throws Exception {
        AppUser amina = save("amina", Role.ADMIN);

        mockMvc.perform(put("/api/users/{id}", amina.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"Amina\", \"role\": \"ADMIN\", \"active\": false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'installation doit garder au moins un administrateur actif."));

        assertThat(amina.isActive()).isTrue();
    }

    @Test
    void answersNotFoundForUnknownUser() throws Exception {
        mockMvc.perform(put("/api/users/{id}/pin", java.util.UUID.randomUUID()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pin\": \"9876\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Utilisateur introuvable."));
    }

    @Test
    void directoryGivesTheDisplayNameOfAUserToOtherModules() {
        AppUser karim = users.saveAndFlush(
                new AppUser("karim", "Karim B.", passwordEncoder.encode("caisse-2026"), Role.CASHIER));

        assertThat(directory.displayNameOf(karim.getId())).contains("Karim B.");
        assertThat(directory.displayNameOf(UUID.randomUUID())).isEmpty();
    }

    private AppUser save(String username, Role role) {
        return users.saveAndFlush(new AppUser(username, username, passwordEncoder.encode("caisse-2026"), role));
    }

    private ResultActions logIn(String endpoint, String secretName, String secret) throws Exception {
        return mockMvc.perform(post("/api/auth/" + endpoint).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\": \"karim\", \"%s\": \"%s\"}".formatted(secretName, secret)));
    }

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
