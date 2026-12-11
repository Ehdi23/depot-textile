package com.depottextile.identity.internal;

import com.depottextile.identity.Role;
import java.util.UUID;

record UserResponse(UUID id, String username, String displayName, Role role, boolean active, boolean hasPin) {
}
