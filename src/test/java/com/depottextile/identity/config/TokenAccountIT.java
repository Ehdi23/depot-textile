package com.depottextile.identity.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.identity.Role;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.repository.AppUserRepository;
import com.depottextile.identity.service.TokenIssuer;
import com.depottextile.testsupport.ShopFixture;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * A token only says who calls. Whether the account may still act, and with which rights, is read
 * from the account at every request, with real tokens and no mocked JWT.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class TokenAccountIT {

    private static final String DISABLED = "Ce compte est désactivé : adressez-vous à un administrateur.";
    private static final String UNKNOWN = "Ce jeton ne correspond à aucun compte : reconnectez-vous.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenIssuer tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private String password;

    @BeforeEach
    void startFromAnEmptyJournal() {
        password = "p-" + UUID.randomUUID();
        jdbc.update("delete from audit_entry");
    }

    @AfterEach
    void leaveTheSharedDatabaseAsItWas() {
        jdbc.update("delete from audit_entry");
        jdbc.update("delete from app_user");
    }

    @Test
    void aTokenStopsWorkingAsSoonAsItsAccountIsDeactivated() throws Exception {
        AppUser manager = save("tok.nadia", Role.MANAGER);
        String token = logIn("tok.nadia");
        mockMvc.perform(with(token, get("/api/audit-entries"))).andExpect(status().isOk());

        change(manager, Role.MANAGER, false);

        mockMvc.perform(with(token, get("/api/audit-entries")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(jsonPath("$.detail").value(DISABLED));
        assertThat(refusals()).singleElement().satisfies(line -> {
            assertThat(line.get("ACTION")).isEqualTo("AUTHENTICATION_REFUSED");
            assertThat(line.get("USER_ID")).isEqualTo(manager.getId());
            assertThat(line.get("NEW_VALUE")).isEqualTo("401 GET /api/audit-entries");
            assertThat(line.get("REASON")).isEqualTo("error.authentication.account-disabled");
        });
    }

    @Test
    void aDeactivatedAccountChangesNothingWithTheTokenItStillHolds() throws Exception {
        AppUser administrator = save("tok.admin", Role.ADMIN);
        save("tok.second", Role.ADMIN);
        String token = logIn("tok.admin");

        change(administrator, Role.ADMIN, false);

        mockMvc.perform(with(token, post("/api/users")).contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"username\": \"tok.intrus\", \"displayName\": \"Intrus\", \"password\": \"%s\","
                                + " \"role\": \"ADMIN\"}").formatted(password)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(DISABLED));
        assertThat(users.existsByUsername("tok.intrus")).isFalse();
    }

    @Test
    void aReactivatedAccountUsesItsTokenAgain() throws Exception {
        AppUser cashier = save("tok.karim", Role.CASHIER);
        String token = logIn("tok.karim");
        change(cashier, Role.CASHIER, false);
        mockMvc.perform(with(token, get("/api/auth/me"))).andExpect(status().isUnauthorized());

        change(cashier, Role.CASHIER, true);

        mockMvc.perform(with(token, get("/api/auth/me"))).andExpect(status().isOk());
    }

    @Test
    void aDemotedAccountLosesItsRightsWithTheTokenItStillHolds() throws Exception {
        AppUser manager = save("tok.nadia", Role.MANAGER);
        String token = logIn("tok.nadia");
        mockMvc.perform(with(token, get("/api/audit-entries"))).andExpect(status().isOk());

        change(manager, Role.CASHIER, true);

        mockMvc.perform(with(token, get("/api/audit-entries"))).andExpect(status().isForbidden());
        mockMvc.perform(with(token, get("/api/auth/me"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CASHIER"));
        assertThat(refusals()).singleElement().satisfies(line -> {
            assertThat(line.get("ACTION")).isEqualTo("ACCESS_DENIED");
            assertThat(line.get("USER_ID")).isEqualTo(manager.getId());
        });
    }

    @Test
    void aPromotedAccountGetsItsNewRightsWithoutLoggingInAgain() throws Exception {
        AppUser cashier = save("tok.karim", Role.CASHIER);
        String token = logIn("tok.karim");
        mockMvc.perform(with(token, get("/api/audit-entries"))).andExpect(status().isForbidden());

        change(cashier, Role.MANAGER, true);

        mockMvc.perform(with(token, get("/api/audit-entries"))).andExpect(status().isOk());
    }

    @Test
    void aTokenThatNamesNoAccountIsRefusedAndTheNameItCarriesIsKept() throws Exception {
        AppUser gone = save("tok.parti", Role.ADMIN);
        String token = tokens.issue(gone, Instant.now()).accessToken();
        jdbc.update("delete from app_user where id = ?", gone.getId());

        mockMvc.perform(with(token, get("/api/users")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(UNKNOWN));
        assertThat(refusals()).singleElement().satisfies(line -> {
            assertThat(line.get("ACTION")).isEqualTo("AUTHENTICATION_REFUSED");
            assertThat(line.get("USER_ID")).isEqualTo(gone.getId());
            assertThat(line.get("REASON")).isEqualTo("error.authentication.unknown-account");
        });
    }

    @Test
    void aTokenThatIsNoLongerGoodDoesNotPreventLoggingInAgain() throws Exception {
        AppUser cashier = save("tok.karim", Role.CASHIER);
        save("tok.nadia", Role.MANAGER);
        String stale = logIn("tok.karim");
        change(cashier, Role.CASHIER, false);

        for (String token : List.of(stale, "not-a-token")) {
            mockMvc.perform(with(token, post("/api/auth/login")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\": \"tok.nadia\", \"password\": \"%s\"}".formatted(password)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.user.username").value("tok.nadia"));
            mockMvc.perform(with(token, get("/actuator/health"))).andExpect(status().isOk());
            mockMvc.perform(with(token, get("/v3/api-docs"))).andExpect(status().isOk());
        }
        assertThat(refusals()).extracting(line -> line.get("ACTION")).containsOnly("LOGIN_SUCCEEDED");
        mockMvc.perform(with(stale, get("/api/auth/me"))).andExpect(status().isUnauthorized());
    }

    private AppUser save(String username, Role role) {
        return users.saveAndFlush(new AppUser(username, username, passwordEncoder.encode(password), role));
    }

    private String logIn(String username) throws Exception {
        String answer = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"%s\", \"password\": \"%s\"}".formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        jdbc.update("delete from audit_entry");
        return JsonPath.read(answer, "$.accessToken");
    }

    private void change(AppUser user, Role role, boolean active) throws Exception {
        mockMvc.perform(put("/api/users/{id}", user.getId()).with(ShopFixture.role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"%s\", \"role\": \"%s\", \"active\": %s}"
                                .formatted(user.getDisplayName(), role, active)))
                .andExpect(status().isOk());
        jdbc.update("delete from audit_entry");
    }

    private static MockHttpServletRequestBuilder with(String token, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private List<Map<String, Object>> refusals() {
        return jdbc.queryForList("select * from audit_entry order by occurred_at, id");
    }
}
