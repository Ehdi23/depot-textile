package com.depottextile.shared;

import org.springframework.http.HttpStatus;

public class ConflictException extends DomainException {

    public ConflictException(String messageKey, Object... arguments) {
        super(HttpStatus.CONFLICT, messageKey, arguments);
    }
}
