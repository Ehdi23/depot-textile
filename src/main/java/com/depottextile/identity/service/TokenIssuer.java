package com.depottextile.identity.service;

import com.depottextile.identity.Role;
import com.depottextile.identity.config.SecurityProperties;
import com.depottextile.identity.dto.TokenResponse;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.mapper.UserMapper;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TokenIssuer {

    private final JwtEncoder encoder;
    private final SecurityProperties properties;
    private final UserMapper mapper;

    public TokenResponse issue(AppUser user, Instant now) {
        Instant expiresAt = now.plus(properties.tokenValidity());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(Role.CLAIM, List.of(user.getRole().name()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenResponse(token, "Bearer", expiresAt, mapper.toResponse(user));
    }
}
