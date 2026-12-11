package com.depottextile;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** Guards the portability of the schema: the same changesets must run on PostgreSQL. */
@SpringBootTest
@ActiveProfiles("local")
@Import(TestcontainersConfiguration.class)
class PostgresCompatibilityIT {

    @Autowired
    private DataSource dataSource;

    @Test
    void startsOnPostgreSql() throws Exception {
        try (var connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("PostgreSQL");
        }
    }

    @Test
    void numbersGeneratedProductReferencesOnPostgreSql() throws Exception {
        try (var connection = dataSource.getConnection();
                var result = connection.createStatement().executeQuery("select nextval('product_reference_seq')")) {
            assertThat(result.next()).isTrue();
            assertThat(result.getLong(1)).isPositive();
        }
    }
}
