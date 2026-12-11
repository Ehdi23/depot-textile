package com.depottextile.identity.dto;

import com.depottextile.identity.util.HashablePassword;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(example = "{\"password\": \"votre-mot-de-passe\"}")
public record PasswordRequest(@NotBlank @Size(min = 8, max = 100) @HashablePassword String password) {
}
