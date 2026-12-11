package com.depottextile.identity.dto;

import com.depottextile.identity.Role;
import com.depottextile.identity.util.HashablePassword;
import com.depottextile.identity.util.Usernames;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(example = "{\"username\": \"amina\", \"displayName\": \"Amina B.\", \"role\": \"CASHIER\", "
        + "\"password\": \"votre-mot-de-passe\", \"pin\": \"0000\"}")
public record UserCreateRequest(
        @NotBlank @Size(max = 50) String username,
        @NotBlank @Size(max = 100) String displayName,
        @NotNull Role role,
        @NotBlank @Size(min = 8, max = 100) @HashablePassword String password,
        @Pattern(regexp = "\\d{4,8}") String pin) {

    public UserCreateRequest {
        username = Usernames.normalize(username);
    }
}
