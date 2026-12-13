package com.depottextile.identity.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.identity.Role;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.repository.AppUserRepository;
import com.depottextile.identity.service.SigningKeyStore;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks the real token validation, without a mocked JWT: only a token signed with the key of
 * this installation, and not expired, is accepted.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class TokenValidationIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SecretKey tokenSigningKey;

    @Autowired
    private RoleHierarchy roleHierarchy;

    @Autowired
    private AppUserRepository users;

    private String account;

    @BeforeEach
    void createTheAccountTheTokensName() {
        account = users.saveAndFlush(new AppUser("val.karim", "Karim", "{noop}unused", Role.CASHIER))
                .getId().toString();
    }

    @Test
    void acceptsTokenSignedByThisInstallation() throws Exception {
        String token = token(tokenSigningKey, Instant.now().plusSeconds(300));

        // Authenticated, so the request reaches the dispatcher: no such endpoint yet.
        mockMvc.perform(get("/api/anything").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsTokenSignedWithAnotherKey() throws Exception {
        SecretKey otherKey = new SecretKeySpec(new byte[SigningKeyStore.KEY_LENGTH_BYTES], SigningKeyStore.ALGORITHM);
        String token = token(otherKey, Instant.now().plusSeconds(300));

        mockMvc.perform(get("/api/anything").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsExpiredToken() throws Exception {
        String token = token(tokenSigningKey, Instant.now().minusSeconds(300));

        mockMvc.perform(get("/api/anything").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void administratorCanDoWhatManagerAndCashierDo() {
        List<GrantedAuthority> administrator = List.of(new SimpleGrantedAuthority(Role.ADMIN.authority()));

        assertThat(roleHierarchy.getReachableGrantedAuthorities(administrator))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_MANAGER", "ROLE_CASHIER");
    }

    @Test
    void cashierCannotDoWhatManagerDoes() {
        List<GrantedAuthority> cashier = List.of(new SimpleGrantedAuthority(Role.CASHIER.authority()));

        assertThat(roleHierarchy.getReachableGrantedAuthorities(cashier))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_CASHIER");
    }

    private String token(SecretKey key, Instant expiresAt) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(account)
                .claim(Role.CLAIM, List.of(Role.CASHIER.name()))
                .issueTime(Date.from(expiresAt.minusSeconds(600)))
                .expirationTime(Date.from(expiresAt))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(key));
        return jwt.serialize();
    }
}
