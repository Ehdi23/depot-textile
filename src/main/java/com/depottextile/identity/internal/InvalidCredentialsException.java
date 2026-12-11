package com.depottextile.identity.internal;

import com.depottextile.shared.DomainException;
import org.springframework.http.HttpStatus;

class InvalidCredentialsException extends DomainException {

    InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "identity.login.invalid");
    }
}
