package com.depottextile.shared.web;

import static org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST;

import com.depottextile.shared.DomainException;
import com.depottextile.shared.RefusedCallerException;
import com.depottextile.shared.RequestRefused;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private static final String REASON = ApiExceptionHandler.class.getName() + ".reason";
    private static final String CALLER = ApiExceptionHandler.class.getName() + ".caller";
    private static final String TRACED = ApiExceptionHandler.class.getName() + ".traced";

    private final ApplicationEventPublisher events;

    ApiExceptionHandler(ApplicationEventPublisher events) {
        this.events = events;
    }

    @ExceptionHandler(DomainException.class)
    ProblemDetail handleDomainException(DomainException exception, Locale locale) {
        String detail = message(exception.getMessageKey(), locale, exception.getArguments());
        if (exception.isTracedAtItsSource()) {
            return ProblemDetail.forStatusAndDetail(exception.getStatus(), detail);
        }
        return problem(exception.getStatus(), detail);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDataIntegrityViolation(Locale locale) {
        return problem(HttpStatus.CONFLICT, message("error.data-conflict", locale));
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail handleChangeMadeByAnotherCallAtTheSameInstant(Locale locale) {
        return problem(HttpStatus.CONFLICT, message("error.concurrent-change", locale));
    }

    @ExceptionHandler(PropertyReferenceException.class)
    ProblemDetail handleUnknownSortField(PropertyReferenceException exception, Locale locale) {
        return problem(HttpStatus.BAD_REQUEST,
                message("error.sort.unknown-field", locale, exception.getPropertyName()));
    }

    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    ProblemDetail handleSortOrPageThatCannotBeApplied(
            InvalidDataAccessApiUsageException exception, WebRequest request, Locale locale) {
        if (request.getParameter("sort") == null && request.getParameter("page") == null) {
            return handleUnexpected(exception, locale);
        }
        LOG.warn("Request refused as an impossible sort or page", exception);
        return problem(HttpStatus.BAD_REQUEST, message("error.page.invalid", locale));
    }

    /** The cause goes to the log, never to the caller: it may name tables, files or values. */
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception exception, Locale locale) {
        LOG.error("Unexpected failure while answering a request", exception);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, message("error.unexpected", locale));
    }

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail handleMissingAuthentication(Locale locale) {
        return problem(HttpStatus.UNAUTHORIZED, message("error.authentication.required", locale));
    }

    @ExceptionHandler(RefusedCallerException.class)
    ProblemDetail handleRefusedCaller(RefusedCallerException exception, WebRequest request, Locale locale) {
        request.setAttribute(CALLER, exception.getCallerName(), SCOPE_REQUEST);
        return problem(HttpStatus.UNAUTHORIZED, message(exception.getMessageKey(), locale));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail handleAccessDenied(Locale locale) {
        return problem(HttpStatus.FORBIDDEN, message("error.access.denied", locale));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        ProblemDetail body = problem(status, message("error.request.unreadable", request.getLocale()));
        return handleExceptionInternal(exception, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String name = exception instanceof MethodArgumentTypeMismatchException argument
                ? argument.getName()
                : exception.getPropertyName();
        ProblemDetail body = problem(status, message("error.request.invalid-parameter", request.getLocale(),
                name, String.valueOf(exception.getValue())));
        return handleExceptionInternal(exception, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException exception, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        ProblemDetail body = problem(status,
                message("error.request.missing-parameter", request.getLocale(), exception.getParameterName()));
        return handleExceptionInternal(exception, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), describe(error, request.getLocale()));
        }
        ProblemDetail body = exception.getBody();
        body.setDetail(message("error.validation", request.getLocale()));
        body.setProperty("errors", errors);
        return handleExceptionInternal(exception, body, headers, status, request);
    }

    private String describe(FieldError error, Locale locale) {
        if (error.isBindingFailure()) {
            return message("error.request.invalid-parameter", locale, error.getField(),
                    String.valueOf(error.getRejectedValue()));
        }
        return error.getDefaultMessage();
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (exception instanceof ErrorResponse refusal && request.getAttribute(REASON, SCOPE_REQUEST) == null) {
            request.setAttribute(REASON, refusal.getDetailMessageCode(), SCOPE_REQUEST);
        }
        trace(status);
        return super.handleExceptionInternal(exception, body, headers, status, request);
    }

    private ProblemDetail problem(HttpStatusCode status, String detail) {
        trace(status);
        return ProblemDetail.forStatusAndDetail(status, detail);
    }

    /** A journal that cannot be written must not replace the answer the caller is waiting for. */
    private void trace(HttpStatusCode status) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes current)
                || current.getAttribute(TRACED, SCOPE_REQUEST) != null) {
            return;
        }
        current.setAttribute(TRACED, Boolean.TRUE, SCOPE_REQUEST);
        try {
            events.publishEvent(new RequestRefused(status.value(), current.getRequest().getMethod(),
                    current.getRequest().getRequestURI(), (String) current.getAttribute(REASON, SCOPE_REQUEST),
                    callerName(current)));
        } catch (DataAccessException | TransactionException journalIsDown) {
            LOG.error("A refused request could not be traced", journalIsDown);
        }
    }

    private static String callerName(RequestAttributes current) {
        if (current.getAttribute(CALLER, SCOPE_REQUEST) instanceof String refusedCaller) {
            return refusedCaller;
        }
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        return caller == null ? null : caller.getName();
    }

    private String message(String key, Locale locale, Object... arguments) {
        RequestAttributes current = RequestContextHolder.getRequestAttributes();
        if (current != null) {
            current.setAttribute(REASON, key, SCOPE_REQUEST);
        }
        return Objects.requireNonNull(getMessageSource()).getMessage(key, arguments, locale);
    }
}
