package org.jobsite.kernel.integration.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.util.List;
import org.jobsite.kernel.integration.support.KernelIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R24 on the database migrated by the real {@code ModuleFlywayMigrator} (Foundations §7.4 item 3):
 * the shared kernel test context migrates the fixture schemas plus {@code db/kernel} at startup.
 * Complements {@link NoCrossSchemaForeignKeysIT}, which covers every enabled module.
 */
class MigratedContextForeignKeysIT extends KernelIntegrationTest {

  @Test
  @DisplayName(
      "T-KRN-182 R24 the database migrated by ModuleFlywayMigrator has outbox/inbox in every fixture schema and no cross-schema foreign key")
  void migratedContextHasNoCrossSchemaForeignKeys() throws Exception {
    for (String schema : List.of("kernel_alpha", "kernel_beta", "kernel_gamma")) {
      List<String> tables =
          jdbc.sql(
                  "SELECT table_name FROM information_schema.tables WHERE table_schema = :s"
                      + " AND table_name IN ('outbox', 'inbox', 'flyway_schema_history')")
              .param("s", schema)
              .query(String.class)
              .list();
      assertThat(tables)
          .as("kernel tables in %s", schema)
          .containsExactlyInAnyOrder("outbox", "inbox", "flyway_schema_history");
    }
    try (Connection c = dataSource.getConnection()) {
      assertThat(CrossSchemaForeignKeys.find(c)).as("cross-schema foreign keys").isEmpty();
    }
  }
}
