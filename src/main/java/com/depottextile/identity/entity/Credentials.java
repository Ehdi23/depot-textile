package com.depottextile.identity.entity;

import java.util.UUID;

public record Credentials(UUID userId, boolean active, String passwordHash, String pinHash) {

    public String hashFor(boolean pinLogin) {
        return pinLogin ? pinHash : passwordHash;
    }
}
