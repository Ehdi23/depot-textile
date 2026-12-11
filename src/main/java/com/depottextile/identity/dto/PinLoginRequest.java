package com.depottextile.identity.dto;

import com.depottextile.identity.util.Usernames;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(example = "{\"username\": \"caissier\", \"pin\": \"0000\"}")
public record PinLoginRequest(@NotBlank String username, @NotBlank String pin) {

    public PinLoginRequest {
        username = Usernames.normalize(username);
    }
}
