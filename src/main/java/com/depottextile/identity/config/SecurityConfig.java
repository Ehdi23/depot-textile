package com.depottextile.identity.config;

import com.depottextile.identity.Role;
import com.depottextile.identity.service.SigningKeyStore;
import com.depottextile.identity.service.TokenAccounts;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.util.Arrays;
import java.util.List;
import javax.crypto.SecretKey;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Stateless API: every request needs a token signed by this installation, except the public
 * endpoints listed here (health probe and OpenAPI documentation).
 */
@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(SecurityProperties.class)
public class SecurityConfig {

    private static final String[] PUBLIC_ENDPOINTS = {
        "/actuator/health/**",
        "/v3/api-docs/**",
        "/v3/api-docs.yaml",
        "/swagger-ui/**",
        "/swagger-ui.html",
        "/api/auth/setup",
        "/api/auth/login",
        "/api/auth/pin-login",
    };

    private static final String[] ENDPOINTS_CALLED_WITHOUT_TOKEN = {
        "/api/auth/setup",
        "/api/auth/login",
        "/api/auth/pin-login",
    };

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http, SecurityProblemHandler problems, TokenAccounts accounts) throws Exception {
        http
                .csrf(csrf -> csrf.ignoringRequestMatchers(ENDPOINTS_CALLED_WITHOUT_TOKEN))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(server -> server
                        .authenticationEntryPoint(problems)
                        .bearerTokenResolver(tokenWhereOneIsNeeded())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(accounts)))
                .exceptionHandling(refusals -> refusals.accessDeniedHandler(problems))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        return http.build();
    }

    @Bean
    public SecretKey tokenSigningKey(SecurityProperties properties) {
        return SigningKeyStore.loadOrCreate(properties.signingKeyFile());
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey tokenSigningKey) {
        return NimbusJwtDecoder.withSecretKey(tokenSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey tokenSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(tokenSigningKey));
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** An administrator can do what a manager does, and a manager what a cashier does. */
    @Bean
    public static RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.withDefaultRolePrefix()
                .role(Role.ADMIN.name()).implies(Role.MANAGER.name())
                .role(Role.MANAGER.name()).implies(Role.CASHIER.name())
                .build();
    }

    private static BearerTokenResolver tokenWhereOneIsNeeded() {
        BearerTokenResolver header = new DefaultBearerTokenResolver();
        List<RequestMatcher> open = Arrays.stream(PUBLIC_ENDPOINTS)
                .<RequestMatcher>map(PathPatternRequestMatcher.withDefaults()::matcher).toList();
        RequestMatcher needsNoToken = new OrRequestMatcher(open);
        return request -> needsNoToken.matches(request) ? null : header.resolve(request);
    }
}
