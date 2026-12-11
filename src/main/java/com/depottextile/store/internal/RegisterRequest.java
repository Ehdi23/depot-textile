package com.depottextile.store.internal;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record RegisterRequest(@NotBlank @Size(max = 20) String code, @NotBlank @Size(max = 100) String name, Boolean active) {

    RegisterRequest {
        code = Codes.normalize(code);
        name = Texts.trimToNull(name);
        active = active == null || active;
    }
}
