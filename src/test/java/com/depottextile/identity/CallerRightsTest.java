package com.depottextile.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.depottextile.identity.config.SecurityConfig;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class CallerRightsTest {

    private final CallerRights rights = new CallerRights(SecurityConfig.roleHierarchy());

    @AfterEach
    void forgetCaller() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aRoleGivesItsOwnRightsAndThoseOfTheRolesBelow() {
        callerIs(Role.MANAGER);

        assertThat(rights.atLeast(Role.CASHIER)).isTrue();
        assertThat(rights.atLeast(Role.MANAGER)).isTrue();
        assertThat(rights.atLeast(Role.ADMIN)).isFalse();
    }

    @Test
    void aCashierIsNotAManagerAndAnAdministratorIsOne() {
        callerIs(Role.CASHIER);
        assertThat(rights.atLeast(Role.MANAGER)).isFalse();

        callerIs(Role.ADMIN);
        assertThat(rights.atLeast(Role.MANAGER)).isTrue();
    }

    @Test
    void nobodyHasNoRight() {
        assertThat(rights.atLeast(Role.CASHIER)).isFalse();
    }

    private static void callerIs(Role role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "caller", "n/a", List.of(new SimpleGrantedAuthority(role.authority()))));
    }
}
