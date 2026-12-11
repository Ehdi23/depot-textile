package com.depottextile;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Guards the daily life of a shop computer: it is switched off every evening, so the application
 * must start again on the data directory it already wrote, without replaying its migrations and
 * with the same signing key.
 */
class StoreRestartIT {

    @TempDir
    private Path dataDir;

    @Test
    void startsAgainOnItsExistingDataDirectory() {
        byte[] keyOfFirstStart;
        int changesetsOfFirstStart;
        try (ConfigurableApplicationContext context = start()) {
            keyOfFirstStart = context.getBean(SecretKey.class).getEncoded();
            changesetsOfFirstStart = appliedChangesets(context);
        }

        try (ConfigurableApplicationContext context = start()) {
            assertThat(context.getBean(SecretKey.class).getEncoded()).isEqualTo(keyOfFirstStart);
            assertThat(appliedChangesets(context)).isEqualTo(changesetsOfFirstStart).isPositive();
        }
    }

    private ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(DepotTextileApplication.class)
                .profiles("store")
                .properties(
                        "DEPOT_TEXTILE_DATA_DIR=" + dataDir.toString().replace('\\', '/'),
                        "DB_PASSWORD=store-restart-it",
                        "server.port=0")
                .run();
    }

    private static int appliedChangesets(ConfigurableApplicationContext context) {
        Integer count = context.getBean(JdbcTemplate.class)
                .queryForObject("select count(*) from databasechangelog", Integer.class);
        return count == null ? 0 : count;
    }
}
