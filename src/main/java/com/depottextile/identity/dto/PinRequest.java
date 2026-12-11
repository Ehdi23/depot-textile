package com.depottextile.identity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record PinRequest(@NotNull @Pattern(regexp = "\\d{4,8}") String pin) {
}
