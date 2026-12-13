package com.depottextile.shared;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Carries a message key, never a text: the error handler resolves it in the language of the caller. */
@Getter
public abstract class DomainException extends RuntimeException {

    private final HttpStatus status;
    private final String messageKey;
    private final transient Object[] arguments;

    protected DomainException(HttpStatus status, String messageKey, Object... arguments) {
        super(messageKey);
        this.status = status;
        this.messageKey = messageKey;
        this.arguments = arguments.clone();
    }

    public Object[] getArguments() {
        return arguments.clone();
    }

    public boolean isTracedAtItsSource() {
        return false;
    }
}
