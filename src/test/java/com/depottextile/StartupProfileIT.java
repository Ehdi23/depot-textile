package com.depottextile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** Without a known profile Spring Boot starts on a database in memory: a shop would lose its day. */
class StartupProfileIT {

    @TempDir
    private Path dataDir;

    @Test
    void refusesToStartWithoutAProfile() {
        assertThatThrownBy(() -> start().run())
                .hasStackTraceContaining("profile");

        assertThat(dataDir).isEmptyDirectory();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Store", "shop", "demo"})
    void refusesToStartWithAProfileThatIsNeitherLocalNorStore(String profile) {
        assertThatThrownBy(() -> start().profiles(profile).properties("DEMO_PASSWORD=not-used-here").run())
                .hasStackTraceContaining("profile");

        assertThat(dataDir).isEmptyDirectory();
    }

    private SpringApplicationBuilder start() {
        return new SpringApplicationBuilder(DepotTextileApplication.class)
                .properties(
                        "DEPOT_TEXTILE_DATA_DIR=" + dataDir.toString().replace('\\', '/'),
                        "DB_PASSWORD=startup-profile-it",
                        "server.port=0");
    }
}
