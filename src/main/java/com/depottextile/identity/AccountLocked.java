package com.depottextile.identity;

import java.time.Instant;
import java.util.UUID;

public record AccountLocked(UUID userId, Instant until) {
}
