package com.depottextile.identity.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record PasswordRequest(@NotBlank @Size(min = 8, max = 100) String password) {
}
