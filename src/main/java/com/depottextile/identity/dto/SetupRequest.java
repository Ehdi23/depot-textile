package com.depottextile.identity.dto;

import com.depottextile.identity.util.HashablePassword;
import com.depottextile.identity.util.Usernames;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(example = "{\"username\": \"admin\", \"displayName\": \"Administrateur\", "
        + "\"password\": \"votre-mot-de-passe\"}")
public record SetupRequest(
        @NotBlank @Size(max = 50) String username,
        @NotBlank @Size(max = 100) String displayName,
        @NotBlank @Size(min = 8, max = 100) @HashablePassword String password) {

    public SetupRequest {
        username = Usernames.normalize(username);
    }
}
