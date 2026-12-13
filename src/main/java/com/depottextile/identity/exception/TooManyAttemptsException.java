package com.depottextile.identity.exception;

import com.depottextile.shared.DomainException;
import org.springframework.http.HttpStatus;

public class TooManyAttemptsException extends DomainException {

    public TooManyAttemptsException() {
        super(HttpStatus.TOO_MANY_REQUESTS, "identity.login.locked");
    }

    @Override
    public boolean isTracedAtItsSource() {
        return true;
    }
}
