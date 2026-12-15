package com.depottextile.inventory.exception;

import com.depottextile.shared.DomainException;
import org.springframework.http.HttpStatus;

public class InvalidStockSplitException extends DomainException {

    public InvalidStockSplitException(String messageKey) {
        super(HttpStatus.BAD_REQUEST, messageKey);
    }
}
