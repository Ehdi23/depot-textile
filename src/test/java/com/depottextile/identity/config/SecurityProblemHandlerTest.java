package com.depottextile.identity.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerExceptionResolver;

class SecurityProblemHandlerTest {

    private final HandlerExceptionResolver resolver = mock(HandlerExceptionResolver.class);
    private final SecurityProblemHandler handler = new SecurityProblemHandler(resolver);
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final AccessDeniedException denied = new AccessDeniedException("refused by a filter");

    @AfterEach
    void forgetTheCaller() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aRefusalOfACallerNobodyKnowsIsARequestToLogIn() throws Exception {
        handler.handle(request, response, denied);

        assertThat(response.getHeader("WWW-Authenticate")).startsWith("Bearer");
        verify(resolver).resolveException(eq(request), eq(response), isNull(), any(AuthenticationException.class));
    }

    @Test
    void aRefusalOfAnAnonymousCallerIsARequestToLogIn() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "key", "anonymous", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));

        handler.handle(request, response, denied);

        verify(resolver).resolveException(eq(request), eq(response), isNull(), any(AuthenticationException.class));
    }

    @Test
    void aRefusalOfAKnownCallerIsARefusalOfItsRole() throws Exception {
        TestingAuthenticationToken cashier = new TestingAuthenticationToken("karim", "n/a", "ROLE_CASHIER");
        SecurityContextHolder.getContext().setAuthentication(cashier);

        handler.handle(request, response, denied);

        assertThat(response.getHeader("WWW-Authenticate")).isNull();
        verify(resolver).resolveException(request, response, null, denied);
    }
}
