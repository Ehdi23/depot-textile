package com.depottextile.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SigningKeyStoreTest {

    @TempDir
    private Path directory;

    @Test
    void createsKeyAndItsDirectoryOnFirstStart() throws Exception {
        Path file = directory.resolve("security/token-signing.key");

        SecretKey key = SigningKeyStore.loadOrCreate(file);

        assertThat(key.getAlgorithm()).isEqualTo("HmacSHA256");
        assertThat(key.getEncoded()).hasSize(32);
        assertThat(Files.readAllBytes(file)).isEqualTo(key.getEncoded());
    }

    @Test
    void reusesExistingKeySoTokensSurviveRestart() {
        Path file = directory.resolve("token-signing.key");

        SecretKey first = SigningKeyStore.loadOrCreate(file);
        SecretKey second = SigningKeyStore.loadOrCreate(file);

        assertThat(second.getEncoded()).isEqualTo(first.getEncoded());
    }

    @Test
    void generatesDifferentKeyForEachInstallation() {
        SecretKey one = SigningKeyStore.loadOrCreate(directory.resolve("one.key"));
        SecretKey other = SigningKeyStore.loadOrCreate(directory.resolve("other.key"));

        assertThat(one.getEncoded()).isNotEqualTo(other.getEncoded());
    }

    @Test
    void rejectsCorruptedKeyFileWithInstructions() throws Exception {
        Path file = directory.resolve("token-signing.key");
        Files.write(file, new byte[] {1, 2, 3});

        assertThatThrownBy(() -> SigningKeyStore.loadOrCreate(file))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("corrupted")
                .hasMessageContaining("Restore it from a backup");
    }

    @Test
    void failsClearlyWhenKeyFileCannotBeRead() throws Exception {
        Path file = directory.resolve("token-signing.key");
        Files.createDirectory(file);

        assertThatThrownBy(() -> SigningKeyStore.loadOrCreate(file))
                .isInstanceOf(UncheckedIOException.class)
                .hasMessageContaining("signing key file");
    }
}
