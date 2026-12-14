package com.depottextile.identity.service;

import com.depottextile.identity.entity.Access;
import com.depottextile.identity.repository.AppUserRepository;
import com.depottextile.shared.RefusedCallerException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** The account is read at every request: the role and the validity written in a token may be stale. */
@Component
@RequiredArgsConstructor
public class TokenAccounts implements Converter<Jwt, AbstractAuthenticationToken> {

    private final AppUserRepository users;

    @Override
    public AbstractAuthenticationToken convert(Jwt token) {
        String caller = token.getSubject();
        Access access = idOf(caller).flatMap(users::findAccessById)
                .orElseThrow(() -> new RefusedCallerException("error.authentication.unknown-account", caller));
        if (!access.active()) {
            throw new RefusedCallerException("error.authentication.account-disabled", caller);
        }
        return new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority(access.role().authority())));
    }

    private static Optional<UUID> idOf(String caller) {
        if (caller == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(caller));
        } catch (IllegalArgumentException notAnAccountOfThisInstallation) {
            return Optional.empty();
        }
    }
}
