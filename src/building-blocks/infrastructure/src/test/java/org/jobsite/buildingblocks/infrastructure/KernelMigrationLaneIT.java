package org.jobsite.buildingblocks.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * {@link ModuleFlywayMigrator} kernel lane: a kernel migration ({@code V0_2}) added after a schema
 * already has module migrations ({@code V1}) is still applied, on an empty schema the order is
 * unchanged, and a second run is a no-op.
 */
class KernelMigrationLaneIT {

  private static final ModuleId MODULE = new ModuleId("kernel-lane");
  private static final String SCHEMA = MODULE.schema();

  private static DataSource dataSource;
  private static JdbcClient jdbc;

  @BeforeAll
  static void start() {
    PostgresTestContainer.POSTGRES.start();
    dataSource =
        new DriverManagerDataSource(
            PostgresTestContainer.POSTGRES.getJdbcUrl(),
            PostgresTestContainer.POSTGRES.getUsername(),
            PostgresTestContainer.POSTGRES.getPassword());
    jdbc = JdbcClient.create(dataSource);
  }

  private static ModuleFlywayMigrator migrator() {
    return new ModuleFlywayMigrator(dataSource, List.of(ModuleDescriptor.of(MODULE)));
  }

  private static List<String> history() {
    return jdbc.sql(
            "SELECT version FROM "
                + SCHEMA
                + ".flyway_schema_history WHERE version IS NOT NULL AND success"
                + " ORDER BY installed_rank")
        .query(String.class)
        .list();
  }

  private static boolean indexExists(String name) {
    return jdbc.sql("SELECT count(*) FROM pg_indexes WHERE schemaname = :s AND indexname = :i")
            .param("s", SCHEMA)
            .param("i", name)
            .query(Long.class)
            .single()
        > 0;
  }

  private static boolean columnExists(String table, String column) {
    return jdbc.sql(
                "SELECT count(*) FROM information_schema.columns WHERE table_schema = :s"
                    + " AND table_name = :t AND column_name = :c")
            .param("s", SCHEMA)
            .param("t", table)
            .param("c", column)
            .query(Long.class)
            .single()
        > 0;
  }

  @Test
  @DisplayName(
      "empty schema: kernel V0_1, V0_2 then module V1; an old schema without V0_2 gets it; rerun is a no-op")
  void kernelLane() {
    jdbc.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();

    migrator().migrate();

    assertThat(history()).containsExactly("0.1", "0.2", "1");
    assertThat(indexExists("outbox_published_idx")).isTrue();
    assertThat(indexExists("inbox_unscrubbed_idx")).isTrue();
    assertThat(columnExists("inbox", "payload_scrubbed_at")).isTrue();

    // a schema migrated before V0_2 existed: V0_1 and V1 applied, V0_2 not
    jdbc.sql("DROP INDEX " + SCHEMA + ".outbox_published_idx").update();
    jdbc.sql("DROP INDEX " + SCHEMA + ".inbox_unscrubbed_idx").update();
    jdbc.sql("ALTER TABLE " + SCHEMA + ".inbox DROP COLUMN payload_scrubbed_at").update();
    jdbc.sql("DELETE FROM " + SCHEMA + ".flyway_schema_history WHERE version = '0.2'").update();
    assertThat(history()).containsExactly("0.1", "1");

    migrator().migrate();

    assertThat(history()).containsExactly("0.1", "1", "0.2");
    assertThat(indexExists("outbox_published_idx")).isTrue();
    assertThat(indexExists("inbox_unscrubbed_idx")).isTrue();
    assertThat(columnExists("inbox", "payload_scrubbed_at")).isTrue();

    migrator().migrate();

    assertThat(history()).containsExactly("0.1", "1", "0.2");
  }
}
