package com.depottextile.identity.dto;

import com.depottextile.identity.util.Usernames;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(example = "{\"username\": \"admin\", \"password\": \"votre-mot-de-passe\"}")
public record LoginRequest(@NotBlank String username, @NotBlank String password) {

    public LoginRequest {
        username = Usernames.normalize(username);
    }
}
