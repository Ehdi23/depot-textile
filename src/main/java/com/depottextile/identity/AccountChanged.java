package com.depottextile.identity;

import java.util.UUID;

public record AccountChanged(UUID userId, AccountChange change, String before, String after, UUID changedBy) {

    public static AccountChanged of(UUID userId, AccountChange change, UUID changedBy) {
        return new AccountChanged(userId, change, null, null, changedBy);
    }
}
