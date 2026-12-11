package com.depottextile.identity.internal;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/**
 * Holds the key that signs the access tokens of one installation.
 *
 * <p>The application runs in a shop without a network, so no external identity provider can
 * hold the key. It is generated on the first start and kept in the data directory: tokens stay
 * valid across restarts, and no secret has to be typed or shipped with the installer.
 */
final class SigningKeyStore {

    static final String ALGORITHM = "HmacSHA256";
    static final int KEY_LENGTH_BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();

    private SigningKeyStore() {
    }

    static SecretKey loadOrCreate(Path file) {
        try {
            byte[] key = Files.exists(file) ? read(file) : create(file);
            return new SecretKeySpec(key, ALGORITHM);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read or create the signing key file " + file, e);
        }
    }

    private static byte[] read(Path file) throws IOException {
        byte[] key = Files.readAllBytes(file);
        if (key.length != KEY_LENGTH_BYTES) {
            throw new IllegalStateException("The signing key file " + file + " is corrupted: expected "
                    + KEY_LENGTH_BYTES + " bytes, found " + key.length
                    + ". Restore it from a backup, or delete it to generate a new key"
                    + " (every user will have to sign in again).");
        }
        return key;
    }

    private static byte[] create(Path file) throws IOException {
        byte[] key = new byte[KEY_LENGTH_BYTES];
        RANDOM.nextBytes(key);
        Path directory = file.toAbsolutePath().getParent();
        if (directory != null) {
            Files.createDirectories(directory);
        }
        Files.write(file, key, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        return key;
    }
}
