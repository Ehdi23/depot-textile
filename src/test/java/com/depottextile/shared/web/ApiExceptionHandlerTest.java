package com.depottextile.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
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
}
