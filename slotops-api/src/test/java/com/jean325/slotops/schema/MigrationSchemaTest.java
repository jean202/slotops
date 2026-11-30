package com.jean325.slotops.schema;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * The other tests build their schema from the entities (create-drop), so they never run the Flyway
 * migrations. This test does what production does: apply db/migration, then let Hibernate validate
 * every entity against that schema. A mismatch fails context startup.
 */
@SpringBootTest(properties = {
        // Unlike the shared test URL, no DATABASE_TO_UPPER=false: unquoted DDL identifiers are folded
        // consistently (as PostgreSQL does), so Hibernate's metadata lookup can find the migrated tables.
        "spring.datasource.url=jdbc:h2:mem:slotops_migration;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
class MigrationSchemaTest {

    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void migrationsProduceASchemaTheEntitiesValidateAgainst() {
        Integer applied = jdbcTemplate.queryForObject(
                "select count(*) from \"flyway_schema_history\" where \"success\" = true", Integer.class);
        assertThat(applied).isPositive();
    }
}
