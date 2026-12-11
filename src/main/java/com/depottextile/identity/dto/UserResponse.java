package com.depottextile.identity.dto;

import com.depottextile.identity.Role;
import java.util.UUID;

public record UserResponse(UUID id, String username, String displayName, Role role, boolean active, boolean hasPin) {
}
