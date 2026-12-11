package com.depottextile.identity.internal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

record PinRequest(@NotNull @Pattern(regexp = "\\d{4,8}") String pin) {
}
