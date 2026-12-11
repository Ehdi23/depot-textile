package com.depottextile.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@Schema(example = "{\"pin\": \"0000\"}")
public record PinRequest(@NotNull @Pattern(regexp = "\\d{4,8}") String pin) {
}
