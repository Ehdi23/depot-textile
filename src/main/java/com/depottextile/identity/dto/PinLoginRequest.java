package com.depottextile.identity.dto;

import com.depottextile.identity.util.Usernames;
import jakarta.validation.constraints.NotBlank;

public record PinLoginRequest(@NotBlank String username, @NotBlank String pin) {

    public PinLoginRequest {
        username = Usernames.normalize(username);
    }
}
