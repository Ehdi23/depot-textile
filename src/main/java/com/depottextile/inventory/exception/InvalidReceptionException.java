package com.depottextile.inventory.exception;

import com.depottextile.shared.DomainException;
import org.springframework.http.HttpStatus;

public class InvalidReceptionException extends DomainException {

    public InvalidReceptionException(String messageKey) {
        super(HttpStatus.BAD_REQUEST, messageKey);
    }
}
