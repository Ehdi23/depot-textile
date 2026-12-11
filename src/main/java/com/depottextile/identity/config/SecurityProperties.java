package com.depottextile.identity.config;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("depot-textile.security")
public record SecurityProperties(Path signingKeyFile, Duration tokenValidity) {
}
