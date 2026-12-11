package com.depottextile.identity.util;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.nio.charset.StandardCharsets;

public class HashablePasswordValidator implements ConstraintValidator<HashablePassword, String> {

    private static final int MOST_BYTES_BCRYPT_HASHES = 72;

    @Override
    public boolean isValid(String password, ConstraintValidatorContext context) {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= MOST_BYTES_BCRYPT_HASHES;
    }
}
