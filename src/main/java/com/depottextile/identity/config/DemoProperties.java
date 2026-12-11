package com.depottextile.identity.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("depot-textile.demo")
public record DemoProperties(
        @NotBlank @Size(min = 8, max = 100) String password,
        @Pattern(regexp = "|\\d{4,8}") String pin) {
}
