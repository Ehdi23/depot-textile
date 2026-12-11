package com.depottextile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Real starts of the demo profile: what it must refuse, and what it must never print. */
@ExtendWith(OutputCaptureExtension.class)
class DemoStartupIT {

    private static final String PASSWORD = UUID.randomUUID().toString();

    @TempDir
    private Path dataDir;

    @ParameterizedTest
    @ValueSource(strings = {"demo,store", "store,demo"})
    void refusesToRunInAShopAndLeavesItsDataDirectoryUntouched(String profiles) {
        assertThatThrownBy(() -> application(profiles).run("--DEMO_PASSWORD=" + PASSWORD))
                .hasStackTraceContaining("demo profile");

        assertThat(dataDir).isEmptyDirectory();
    }

    @Test
    void refusesToWriteItsDataInADatabaseFile() {
        String file = dataDir.resolve("db/shop").toString().replace('\\', '/');

        assertThatThrownBy(() -> application("local,demo").run("--DEMO_PASSWORD=" + PASSWORD,
                "--spring.datasource.url=jdbc:h2:file:" + file + ";MODE=PostgreSQL"))
                .hasStackTraceContaining("memory");

        assertThat(dataDir.resolve("db")).doesNotExist();
    }

    @Test
    void refusesToStartWithoutAPassword() {
        assertThatThrownBy(() -> application("local,demo").run(inMemory()))
                .hasStackTraceContaining("DEMO_PASSWORD");
    }

    @ParameterizedTest
    @ValueSource(strings = {"sEcr3t!", "12a4"})
    void neverPrintsARefusedPasswordOrPin(String refused, CapturedOutput output) {
        String[] arguments = refused.length() == 4
                ? new String[] {inMemory(), "--DEMO_PASSWORD=" + PASSWORD, "--DEMO_PIN=" + refused}
                : new String[] {inMemory(), "--DEMO_PASSWORD=" + refused};

        assertThatThrownBy(() -> application("local,demo").run(arguments))
                .satisfies(failure -> assertThat(stackTraceOf(failure)).doesNotContain(refused));

        assertThat(output.getAll()).doesNotContain(refused);
    }

    @Test
    void leavesThePinUnsetWhenNoneIsGiven() {
        try (ConfigurableApplicationContext context = application("local,demo")
                .run(inMemory(), "--DEMO_PASSWORD=" + PASSWORD)) {
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);

            assertThat(jdbc.queryForList("select pin_hash from app_user", String.class))
                    .hasSize(3)
                    .containsOnlyNulls();
            assertThat(jdbc.queryForList("select password_hash from app_user", String.class))
                    .allSatisfy(hash -> assertThat(hash).startsWith("{bcrypt}"));
        }
    }

    private SpringApplicationBuilder application(String profiles) {
        return new SpringApplicationBuilder(DepotTextileApplication.class)
                .profiles(profiles.split(","))
                .properties(
                        "DEPOT_TEXTILE_DATA_DIR=" + dataDir.toString().replace('\\', '/'),
                        "DB_PASSWORD=demo-startup-it",
                        "server.port=0");
    }

    private static String inMemory() {
        return "--spring.datasource.url=jdbc:h2:mem:demo-startup-" + UUID.randomUUID()
                + ";MODE=PostgreSQL;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
    }

    private static String stackTraceOf(Throwable failure) {
        java.io.StringWriter text = new java.io.StringWriter();
        failure.printStackTrace(new java.io.PrintWriter(text));
        return text.toString();
    }
}
