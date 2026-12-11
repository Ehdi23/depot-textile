package com.depottextile.catalog.dto;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NamedRequest(@NotBlank @Size(max = 100) String name) {

    public NamedRequest {
        name = Texts.trimToNull(name);
    }
}
