package com.depottextile.identity;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CallerRights {

    private final RoleHierarchy hierarchy;

    public boolean atLeast(Role role) {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        return caller != null && hierarchy.getReachableGrantedAuthorities(caller.getAuthorities()).stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(role.authority()::equals);
    }
}
