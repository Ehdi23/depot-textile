package com.depottextile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Guards the profile of the shops: a fresh data directory gets its H2 file and its signing key. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("store")
class StoreProfileIT {

    @TempDir
    static Path dataDir;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private MockMvc mockMvc;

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

    @Test
    void doesNotServeTheApiDocumentation() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().isNotFound());
    }
}
