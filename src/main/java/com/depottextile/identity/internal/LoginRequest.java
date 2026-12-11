package com.depottextile.identity.internal;

import jakarta.validation.constraints.NotBlank;

record LoginRequest(@NotBlank String username, @NotBlank String password) {

    LoginRequest {
        username = Usernames.normalize(username);
    }
}
