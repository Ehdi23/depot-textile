package com.depottextile.identity.internal;

import jakarta.validation.constraints.NotBlank;

record PinLoginRequest(@NotBlank String username, @NotBlank String pin) {

    PinLoginRequest {
        username = Usernames.normalize(username);
    }
}
