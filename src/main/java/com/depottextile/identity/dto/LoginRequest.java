package com.depottextile.identity.dto;

import com.depottextile.identity.util.Usernames;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(@NotBlank String username, @NotBlank String password) {

    public LoginRequest {
        username = Usernames.normalize(username);
    }
}
