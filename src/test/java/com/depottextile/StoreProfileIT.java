package com.depottextile;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Guards the {@code store} profile, the one that runs in the shops: the application starts on a
 * fresh data directory, creates its H2 database file and its signing key there.
 */
@SpringBootTest
@ActiveProfiles("store")
class StoreProfileIT {

    @TempDir
    static Path dataDir;

    @Autowired
    private DataSource dataSource;

    @DynamicPropertySource
    static void storeEnvironment(DynamicPropertyRegistry registry) {
        registry.add("DEPOT_TEXTILE_DATA_DIR", () -> dataDir.toString().replace('\\', '/'));
        registry.add("DB_PASSWORD", () -> "store-profile-it");
    }

    @Test
    void keepsItsDatabaseInTheDataDirectory() throws Exception {
        try (var connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getURL()).startsWith("jdbc:h2:file:");
        }
        try (var files = Files.list(dataDir.resolve("db"))) {
            assertThat(files).isNotEmpty();
        }
    }

    @Test
    void createsItsSigningKeyInTheDataDirectory() {
        assertThat(dataDir.resolve("security/token-signing.key")).isRegularFile();
    }
}
