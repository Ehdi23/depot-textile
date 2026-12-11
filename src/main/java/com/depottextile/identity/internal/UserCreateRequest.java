package com.depottextile.identity.internal;

import com.depottextile.identity.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record UserCreateRequest(
        @NotBlank @Size(max = 50) String username,
        @NotBlank @Size(max = 100) String displayName,
        @NotNull Role role,
        @NotBlank @Size(min = 8, max = 100) String password,
        @Pattern(regexp = "\\d{4,8}") String pin) {

    UserCreateRequest {
        username = Usernames.normalize(username);
    }
}
