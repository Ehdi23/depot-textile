package com.depottextile.identity.internal;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("depot-textile.security")
record SecurityProperties(Path signingKeyFile) {
}
