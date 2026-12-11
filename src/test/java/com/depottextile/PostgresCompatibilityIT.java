package com.depottextile;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Guards the portability of the schema: the same Liquibase changesets must run on PostgreSQL
 * and satisfy Hibernate validation there. The shops run H2 today because of their Windows
 * version; this test keeps the door open to PostgreSQL (central server, newer shop computers).
 */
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
}
