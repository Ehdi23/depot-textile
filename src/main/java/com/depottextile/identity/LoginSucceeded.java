package com.depottextile.identity;

import java.util.UUID;

public record LoginSucceeded(UUID userId, boolean withPin) {
}
