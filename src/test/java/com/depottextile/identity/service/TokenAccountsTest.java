package com.depottextile.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.depottextile.identity.Role;
import com.depottextile.identity.entity.Access;
import com.depottextile.identity.repository.AppUserRepository;
import com.depottextile.shared.RefusedCallerException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class TokenAccountsTest {

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final TokenAccounts accounts = new TokenAccounts(users);

    @Test
    void givesTheRoleOfTheAccountAndNotTheOneWrittenInTheToken() {
        UUID id = UUID.randomUUID();
        when(users.findAccessById(id)).thenReturn(Optional.of(new Access(true, Role.CASHIER)));

        AbstractAuthenticationToken caller = accounts.convert(token(id.toString(), Role.ADMIN));

        assertThat(caller.getName()).isEqualTo(id.toString());
        assertThat(caller.isAuthenticated()).isTrue();
        assertThat(caller.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_CASHIER");
    }

    @Test
    void refusesADeactivatedAccountUnderItsName() {
        UUID id = UUID.randomUUID();
        when(users.findAccessById(id)).thenReturn(Optional.of(new Access(false, Role.ADMIN)));

        assertThatThrownBy(() -> accounts.convert(token(id.toString(), Role.ADMIN)))
                .isInstanceOfSatisfying(RefusedCallerException.class, refusal -> {
                    assertThat(refusal).hasMessage("error.authentication.account-disabled");
                    assertThat(refusal.getMessageKey()).isEqualTo("error.authentication.account-disabled");
                    assertThat(refusal.getCallerName()).isEqualTo(id.toString());
                });
    }

    @Test
    void refusesATokenThatNamesNoAccount() {
        UUID id = UUID.randomUUID();
        when(users.findAccessById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accounts.convert(token(id.toString(), Role.ADMIN)))
                .isInstanceOfSatisfying(RefusedCallerException.class, refusal -> {
                    assertThat(refusal.getMessageKey()).isEqualTo("error.authentication.unknown-account");
                    assertThat(refusal.getCallerName()).isEqualTo(id.toString());
                });
    }

    @Test
    void refusesATokenWhoseSubjectIsNotAnAccountIdentifierWithoutSearching() {
        assertThatThrownBy(() -> accounts.convert(token("cashier-1", Role.ADMIN)))
                .isInstanceOfSatisfying(RefusedCallerException.class, refusal ->
                        assertThat(refusal.getMessageKey()).isEqualTo("error.authentication.unknown-account"));
        assertThatThrownBy(() -> accounts.convert(token(null, Role.ADMIN)))
                .isInstanceOfSatisfying(RefusedCallerException.class, refusal ->
                        assertThat(refusal.getCallerName()).isNull());
        verifyNoInteractions(users);
    }

    private static Jwt token(String subject, Role writtenRole) {
        Jwt.Builder token = Jwt.withTokenValue("token").header("alg", "HS256")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60))
                .claim(Role.CLAIM, List.of(writtenRole.name()));
        return subject == null ? token.build() : token.subject(subject).build();
    }
}
