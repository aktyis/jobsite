package org.jobsite.kernel.integration.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * R24 (Foundations §4, §6.4, §7.4 item 3; questions.md §J P1-ARCH-Q6): migrates every enabled
 * module's schema exactly as {@code ModuleFlywayMigrator} does (§7.4 item 1: kernel migrations plus
 * the module's own, one Flyway run per schema) on a fresh PostgreSQL, then fails if any foreign key
 * references a table in a different schema.
 *
 * <p>Enabled module = {@code src/modules/<m>/domain/build.gradle.kts} exists (the same rule as
 * {@code settings.gradle.kts}); schema = folder with dashes as underscores (§3.5). Works for any
 * number of modules. The detector itself is checked against a deliberately broken sample in a
 * separate database.
 */
@Tag("KERNEL")
class NoCrossSchemaForeignKeysIT {

  private static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:16-alpine");

  private static final Path ROOT = repoRoot();
  private static final Path KERNEL_MIGRATIONS =
      ROOT.resolve("src/building-blocks/infrastructure/src/main/resources/db/kernel");

  @BeforeAll
  static void start() {
    POSTGRES.start();
  }

  @AfterAll
  static void stop() {
    POSTGRES.stop();
  }

  static Path repoRoot() {
    String prop = System.getProperty("jobsite.rootDir");
    if (prop != null && !prop.isBlank()) {
      return Path.of(prop).toAbsolutePath().normalize();
    }
    Path dir = Path.of("").toAbsolutePath();
    while (dir != null) {
      if (Files.isRegularFile(dir.resolve("settings.gradle.kts"))
          && Files.isDirectory(dir.resolve("src/modules"))) {
        return dir;
      }
      dir = dir.getParent();
    }
    throw new IllegalStateException("repository root not found; set -Djobsite.rootDir");
  }

  static List<String> enabledModules() throws IOException {
    try (Stream<Path> dirs = Files.list(ROOT.resolve("src/modules"))) {
      return dirs.filter(d -> Files.isRegularFile(d.resolve("domain/build.gradle.kts")))
          .map(d -> d.getFileName().toString())
          .sorted()
          .toList();
    }
  }

  private static void migrate(String jdbcUrl, String folder) {
    String schema = folder.replace('-', '_');
    List<String> locations = new ArrayList<>();
    if (Files.isDirectory(KERNEL_MIGRATIONS)) {
      locations.add("filesystem:" + KERNEL_MIGRATIONS);
    }
    Path own =
        ROOT.resolve(
            "src/modules/" + folder + "/infrastructure/src/main/resources/db/migration/" + schema);
    if (Files.isDirectory(own)) {
      locations.add("filesystem:" + own);
    }
    Flyway.configure()
        .dataSource(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword())
        .schemas(schema)
        .defaultSchema(schema)
        .createSchemas(true)
        .table("flyway_schema_history")
        .locations(locations.toArray(String[]::new))
        .load()
        .migrate();
  }

  private static Connection connect(String jdbcUrl) throws SQLException {
    return DriverManager.getConnection(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
  }

  private static String urlOf(String database) {
    return "jdbc:postgresql://"
        + POSTGRES.getHost()
        + ":"
        + POSTGRES.getMappedPort(5432)
        + "/"
        + database;
  }

  @Test
  @DisplayName(
      "T-KRN-172 R24 no foreign key of any enabled module's migrated schema references another schema")
  void noCrossSchemaForeignKeys() throws Exception {
    List<String> modules = enabledModules();
    assertThat(modules).as("enabled modules below src/modules").isNotEmpty();

    for (String module : modules) {
      migrate(POSTGRES.getJdbcUrl(), module);
    }

    try (Connection c = connect(POSTGRES.getJdbcUrl())) {
      for (String module : modules) {
        String schema = module.replace('-', '_');
        try (Statement st = c.createStatement();
            ResultSet rs =
                st.executeQuery(
                    "SELECT count(*) FROM information_schema.tables WHERE table_schema = '"
                        + schema
                        + "' AND table_name = 'flyway_schema_history'")) {
          rs.next();
          assertThat(rs.getInt(1)).as("schema %s migrated by Flyway", schema).isEqualTo(1);
        }
      }
      assertThat(CrossSchemaForeignKeys.find(c)).as("cross-schema foreign keys").isEmpty();
    }
  }

  @Test
  @DisplayName(
      "T-KRN-173 R24 broken sample: the detector reports a cross-schema foreign key and ignores a same-schema one")
  void detectorFindsBrokenSample() throws Exception {
    try (Connection admin = connect(POSTGRES.getJdbcUrl());
        Statement st = admin.createStatement()) {
      st.execute("CREATE DATABASE r24_selftest");
    }
    try (Connection c = connect(urlOf("r24_selftest"));
        Statement st = c.createStatement()) {
      st.execute("CREATE SCHEMA probe_a");
      st.execute("CREATE SCHEMA probe_b");
      st.execute("CREATE TABLE probe_a.parent (id uuid PRIMARY KEY)");
      st.execute(
          "CREATE TABLE probe_a.sibling (id uuid PRIMARY KEY, parent_id uuid REFERENCES probe_a.parent (id))");
      st.execute(
          "CREATE TABLE probe_b.child (id uuid PRIMARY KEY, parent_id uuid REFERENCES probe_a.parent (id))");

      List<String> found = CrossSchemaForeignKeys.find(c);

      assertThat(found).hasSize(1);
      assertThat(found.get(0)).startsWith("probe_b.child").endsWith("-> probe_a.parent");
    }
  }
}
