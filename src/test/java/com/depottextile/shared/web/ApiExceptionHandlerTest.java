package com.depottextile.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.depottextile.shared.RefusedCallerException;
import com.depottextile.shared.RequestRefused;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.request.ServletWebRequest;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler(event -> { });

    @Test
    void valueThatDoesNotFitAPropertyNamesThePropertyAndTheValue() {
        handler.setMessageSource(new MessagesConfig().messageSource());
        TypeMismatchException mismatch = new TypeMismatchException("abc", Integer.class);
        mismatch.initPropertyName("quantity");

        ResponseEntity<Object> response = handler.handleTypeMismatch(mismatch, new HttpHeaders(),
                HttpStatus.BAD_REQUEST, new ServletWebRequest(new MockHttpServletRequest()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isInstanceOfSatisfying(ProblemDetail.class, problem ->
                assertThat(problem.getDetail()).isEqualTo("La valeur « abc » n'est pas valide pour « quantity »."));
    }

    @Test
    void changeLostToAnotherCallAtTheSameInstantIsAConflictSaidInFrench() {
        handler.setMessageSource(new MessagesConfig().messageSource());

        ProblemDetail problem = handler.handleChangeMadeByAnotherCallAtTheSameInstant(Locale.FRENCH);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(problem.getDetail())
                .isEqualTo("Cette donnée vient d'être modifiée par une autre demande. Rechargez et réessayez.");
    }

    @Test
    void aRefusedCallerIsTracedUnderItsOwnNameWhateverTheSecurityContextHolds() {
        List<Object> events = new ArrayList<>();
        ApiExceptionHandler traced = new ApiExceptionHandler(events::add);
        traced.setMessageSource(new MessagesConfig().messageSource());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/stock");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("someone-else", "none"));
        try {
            ProblemDetail problem = traced.handleRefusedCaller(
                    new RefusedCallerException("error.authentication.account-disabled", "the-caller"),
                    new ServletWebRequest(request), Locale.FRENCH);

            assertThat(problem.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
            assertThat(events).singleElement().isEqualTo(new RequestRefused(HttpStatus.UNAUTHORIZED.value(), "GET",
                    "/api/stock", "error.authentication.account-disabled", "the-caller"));
        } finally {
            SecurityContextHolder.clearContext();
            RequestContextHolder.resetRequestAttributes();
        }
    }
}
