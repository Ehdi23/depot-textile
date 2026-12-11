package com.depottextile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.core.env.StandardEnvironment;

/** Spring keeps an unresolved placeholder as the value: the password would be readable in the repository. */
class StoreDatabasePasswordIT {

    @TempDir
    private Path dataDir;

    @Test
    void refusesToStartWithoutADatabasePassword() {
        assertThatThrownBy(() -> start().run())
                .hasStackTraceContaining("DB_PASSWORD");

        assertThat(dataDir.resolve("db")).doesNotExist();
    }

    @Test
    void refusesToStartWithABlankDatabasePassword() {
        assertThatThrownBy(() -> start().properties("DB_PASSWORD= ").run())
                .hasStackTraceContaining("DB_PASSWORD");

        assertThat(dataDir.resolve("db")).doesNotExist();
    }

    private SpringApplicationBuilder start() {
        StandardEnvironment withoutTheVariablesOfThisMachine = new StandardEnvironment();
        withoutTheVariablesOfThisMachine.getPropertySources()
                .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        return new SpringApplicationBuilder(DepotTextileApplication.class)
                .environment(withoutTheVariablesOfThisMachine)
                .profiles("store")
                .properties(
                        "DEPOT_TEXTILE_DATA_DIR=" + dataDir.toString().replace('\\', '/'),
                        "server.port=0");
    }
}
