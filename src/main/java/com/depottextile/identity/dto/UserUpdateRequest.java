package com.depottextile.identity.dto;

import com.depottextile.identity.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UserUpdateRequest(
        @NotBlank @Size(max = 100) String displayName, @NotNull Role role, @NotNull Boolean active) {
}
