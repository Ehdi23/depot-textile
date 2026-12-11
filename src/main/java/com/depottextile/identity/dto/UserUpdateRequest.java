package com.depottextile.identity.dto;

import com.depottextile.identity.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(example = "{\"displayName\": \"Amina B.\", \"role\": \"MANAGER\", \"active\": true}")
public record UserUpdateRequest(
        @NotBlank @Size(max = 100) String displayName, @NotNull Role role, @NotNull Boolean active) {
}
