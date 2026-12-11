package com.depottextile.identity.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/**
 * A shop has no network, so no external identity provider can hold the signing key: it is
 * generated on the first start and kept in the data directory, so tokens survive a restart.
 */
public final class SigningKeyStore {

    public static final String ALGORITHM = "HmacSHA256";
    public static final int KEY_LENGTH_BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();

    private SigningKeyStore() {
    }

    public static SecretKey loadOrCreate(Path file) {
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
