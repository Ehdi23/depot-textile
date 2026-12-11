package com.depottextile.store.dto;

import com.depottextile.shared.Texts;
import com.depottextile.store.util.Codes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 20) String code, @NotBlank @Size(max = 100) String name, Boolean active) {

    public RegisterRequest {
        code = Codes.normalize(code);
        name = Texts.trimToNull(name);
        active = active == null || active;
    }
}
