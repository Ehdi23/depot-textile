package com.depottextile.identity.entity;

import com.depottextile.identity.Role;

public record Access(boolean active, Role role) {
}
