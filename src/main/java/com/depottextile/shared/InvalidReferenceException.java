package com.depottextile.shared;

import org.springframework.http.HttpStatus;

public class InvalidReferenceException extends DomainException {

    public InvalidReferenceException(String messageKey, Object... arguments) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, messageKey, arguments);
    }
}
