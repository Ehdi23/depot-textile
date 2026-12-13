package com.depottextile.identity.exception;

import com.depottextile.shared.DomainException;
import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends DomainException {

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "identity.login.invalid");
    }

    @Override
    public boolean isTracedAtItsSource() {
        return true;
    }
}
