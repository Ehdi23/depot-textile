package com.depottextile.identity.util;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** bcrypt refuses more than 72 bytes, and an accented letter takes two: a length in characters is not enough. */
@Documented
@Constraint(validatedBy = HashablePasswordValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface HashablePassword {

    String message() default "{identity.password.too-long}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
