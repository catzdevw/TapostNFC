package ph.tapost;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Requires PostgreSQL with DB_HOST/DB_PORT/DB_NAME/DB_USERNAME/DB_PASSWORD set.
 * Exercises the real Spring Boot context, datasource, Flyway V1 and Hibernate validation.
 */
@SpringBootTest
class DatabaseMigrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;

    @Test void databaseStartsAndVersionOneMigrationIsApplied() {
        Integer tableCount = jdbc.queryForObject(
            "select count(*) from information_schema.tables where table_schema = 'public' and table_name = 'schema_metadata'",
            Integer.class);
        assertThat(tableCount).isEqualTo(1);

        Integer migrationCount = jdbc.queryForObject(
            "select count(*) from flyway_schema_history where version = '1' and success = true",
            Integer.class);
        assertThat(migrationCount).isEqualTo(1);

        assertThat(flyway.info().current()).isNotNull();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("3");
    }
}
