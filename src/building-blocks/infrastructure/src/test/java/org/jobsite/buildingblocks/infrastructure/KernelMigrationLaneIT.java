package org.jobsite.buildingblocks.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.api.exception.FlywayValidateException;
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
 * unchanged, and a second run is a no-op. Pass 1 applies no module migration, a module migration is
 * never applied out of order, and only MISSING kernel versions are tolerated (rollback, review
 * KERNEL-W3 S1, S6).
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

  private static final ModuleId GAP = new ModuleId("lane-gap");
  private static final ModuleDescriptor GAP_BEFORE =
      new ModuleDescriptor(GAP, "classpath:db/lane_gap/before");
  private static final ModuleDescriptor GAP_AFTER =
      new ModuleDescriptor(GAP, "classpath:db/lane_gap/after");

  private static ModuleFlywayMigrator migrator() {
    return migrator(ModuleDescriptor.of(MODULE));
  }

  private static ModuleFlywayMigrator migrator(ModuleDescriptor descriptor) {
    return new ModuleFlywayMigrator(dataSource, List.of(descriptor));
  }

  private static List<String> history() {
    return history(SCHEMA);
  }

  private static List<String> history(String schema) {
    return jdbc.sql(
            "SELECT version FROM "
                + schema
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

  private static boolean tableExists(String schema, String table) {
    return jdbc.sql(
                "SELECT count(*) FROM information_schema.tables WHERE table_schema = :s"
                    + " AND table_name = :t")
            .param("s", schema)
            .param("t", table)
            .query(Long.class)
            .single()
        > 0;
  }

  /** Records an applied migration the current classpath does not have (an older/newer binary). */
  private static void fakeApplied(String schema, String version) {
    jdbc.sql(
            "INSERT INTO "
                + schema
                + ".flyway_schema_history (installed_rank, version, description, type, script,"
                + " checksum, installed_by, execution_time, success) SELECT"
                + " max(installed_rank) + 1, :v, 'not on this classpath', 'SQL', :script, 0,"
                + " current_user, 0, true FROM "
                + schema
                + ".flyway_schema_history")
        .param("v", version)
        .param("script", "V" + version.replace('.', '_') + "__not_on_this_classpath.sql")
        .update();
  }

  private static void drop(String schema) {
    jdbc.sql("DROP SCHEMA IF EXISTS " + schema + " CASCADE").update();
  }

  @Test
  @DisplayName("pass 1 (kernel lane) applies the kernel migrations only, never a module migration")
  void kernelLaneAppliesNoModuleMigration() {
    drop(SCHEMA);

    int applied = migrator().migrateKernelLane(ModuleDescriptor.of(MODULE));

    assertThat(applied).isEqualTo(2);
    assertThat(history()).containsExactly("0.1", "0.2");
    assertThat(tableExists(SCHEMA, "lane_item")).isFalse();

    migrator().migrate();

    assertThat(history()).containsExactly("0.1", "0.2", "1");
    assertThat(tableExists(SCHEMA, "lane_item")).isTrue();
  }

  @Test
  @DisplayName(
      "a module migration added below an applied one (V2 after V3) is refused, not applied out of order")
  void moduleMigrationNeverOutOfOrder() {
    drop(GAP.schema());
    migrator(GAP_BEFORE).migrate();
    assertThat(history(GAP.schema())).containsExactly("0.1", "0.2", "1", "3");

    assertThatThrownBy(() -> migrator(GAP_AFTER).migrate())
        .isInstanceOf(FlywayValidateException.class)
        .hasMessageContaining("resolved migration not applied")
        .hasMessageContaining(": 2");
    assertThat(history(GAP.schema())).containsExactly("0.1", "0.2", "1", "3");
    assertThat(tableExists(GAP.schema(), "gap_two")).isFalse();
  }

  @Test
  @DisplayName(
      "rollback (S1): an applied kernel version the binary does not know (MISSING) is tolerated")
  void missingKernelVersionTolerated() {
    drop(GAP.schema());
    migrator(GAP_BEFORE).migrate();
    // a newer binary applied kernel V0_3 after module V3; this (older) binary does not have it
    fakeApplied(GAP.schema(), "0.3");

    migrator(GAP_BEFORE).migrate();

    assertThat(history(GAP.schema())).containsExactly("0.1", "0.2", "1", "3", "0.3");
  }

  @Test
  @DisplayName("an applied module version the binary does not know (MISSING) still fails the start")
  void missingModuleVersionRefused() {
    drop(GAP.schema());
    migrator(GAP_AFTER).migrate();
    assertThat(history(GAP.schema())).containsExactly("0.1", "0.2", "1", "2", "3");

    assertThatThrownBy(() -> migrator(GAP_BEFORE).migrate())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("[2]")
        .hasMessageContaining("not found on the classpath");
  }

  @Test
  @DisplayName("a newer applied module version (FUTURE, rollback of a module release) is tolerated")
  void futureModuleVersionTolerated() {
    drop(GAP.schema());
    migrator(GAP_BEFORE).migrate();
    fakeApplied(GAP.schema(), "4");

    migrator(GAP_BEFORE).migrate();

    assertThat(history(GAP.schema())).containsExactly("0.1", "0.2", "1", "3", "4");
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
