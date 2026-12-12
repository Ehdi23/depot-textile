package com.depottextile.identity.config;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("depot-textile.demo")
public record DemoProperties(String password, String pin) {

    private static final int SHORTEST_PASSWORD = 8;
    private static final int MOST_BYTES_BCRYPT_HASHES = 72;

    /** Checked by hand: a Bean Validation failure at binding prints the refused value in the log. */
    public void requireUsable() {
        requireUsablePassword();
        if (hasPin() && !pin.matches("\\d{4,8}")) {
            throw new IllegalStateException("DEMO_PIN must have 4 to 8 digits");
        }
    }

    private void requireUsablePassword() {
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("The demo profile needs a password: set DEMO_PASSWORD");
        }
        if (password.length() < SHORTEST_PASSWORD
                || password.getBytes(StandardCharsets.UTF_8).length > MOST_BYTES_BCRYPT_HASHES) {
            throw new IllegalStateException("DEMO_PASSWORD must have at least 8 characters and at most 72 bytes");
        }
    }

    public boolean hasPin() {
        return pin != null && !pin.isEmpty();
    }

    @Override
    public String toString() {
        return "DemoProperties[secrets hidden]";
    }
}
