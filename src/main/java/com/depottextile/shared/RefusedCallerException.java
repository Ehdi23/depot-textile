package com.depottextile.shared;

import lombok.Getter;
import org.springframework.security.core.AuthenticationException;

@Getter
public class RefusedCallerException extends AuthenticationException {

    private static final long serialVersionUID = 1L;

    private final String messageKey;
    private final String callerName;

    public RefusedCallerException(String messageKey, String callerName) {
        super(messageKey);
        this.messageKey = messageKey;
        this.callerName = callerName;
    }
}
