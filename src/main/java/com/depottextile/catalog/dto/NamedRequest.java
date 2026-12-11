package com.depottextile.catalog.dto;

import com.depottextile.shared.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(example = "{\"name\": \"Chemises\"}")
public record NamedRequest(@NotBlank @Size(max = 100) String name) {

    public NamedRequest {
        name = Texts.trimToNull(name);
    }
}
