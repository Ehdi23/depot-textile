package com.depottextile.inventory.exception;

import com.depottextile.shared.DomainException;
import org.springframework.http.HttpStatus;

public class InvalidStockQueryException extends DomainException {

    public InvalidStockQueryException(String messageKey, Object... arguments) {
        super(HttpStatus.BAD_REQUEST, messageKey, arguments);
    }
}
