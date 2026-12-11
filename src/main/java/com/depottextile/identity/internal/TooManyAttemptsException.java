package com.depottextile.identity.internal;

import com.depottextile.shared.DomainException;
import org.springframework.http.HttpStatus;

class TooManyAttemptsException extends DomainException {

    TooManyAttemptsException() {
        super(HttpStatus.TOO_MANY_REQUESTS, "identity.login.locked");
    }
}
