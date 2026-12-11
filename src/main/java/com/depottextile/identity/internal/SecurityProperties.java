package com.depottextile.identity.internal;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Security settings.
 *
 * @param signingKeyFile file that holds the key signing the access tokens; created on first start
 */
@ConfigurationProperties("depot-textile.security")
record SecurityProperties(Path signingKeyFile) {
}
