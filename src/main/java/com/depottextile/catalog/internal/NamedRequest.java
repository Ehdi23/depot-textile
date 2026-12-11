package com.depottextile.catalog.internal;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record NamedRequest(@NotBlank @Size(max = 100) String name) {

    NamedRequest {
        name = Texts.trimToNull(name);
    }
}
