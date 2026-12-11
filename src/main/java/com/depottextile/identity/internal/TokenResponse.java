package com.depottextile.identity.internal;

import java.time.Instant;

record TokenResponse(String accessToken, String tokenType, Instant expiresAt, UserResponse user) {
}
