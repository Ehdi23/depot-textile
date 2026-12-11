package com.depottextile.store.dto;

import com.depottextile.shared.Texts;
import com.depottextile.store.util.Codes;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(example = "{\"code\": \"C3\", \"name\": \"Caisse 3\", \"active\": true}")
public record RegisterRequest(
        @NotBlank @Size(max = 20) String code, @NotBlank @Size(max = 100) String name, Boolean active) {

    public RegisterRequest {
        code = Codes.normalize(code);
        name = Texts.trimToNull(name);
        active = active == null || active;
    }
}
