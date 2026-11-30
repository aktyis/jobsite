package org.jobsite.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import org.jobsite.architecture.rules.MigrationRules;
import org.jobsite.architecture.rules.RepoRoot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Foundations §4 R22/R23 and §6.4 on the real migrations below {@code src/}. */
@DisplayName("Migration rules on the repository (Foundations §4 R22, R23, §6.4)")
class MigrationRulesTest {

  private static MigrationRules rules;

  @BeforeAll
  static void scan() {
    rules = MigrationRules.of(RepoRoot.get());
  }

  @Test
  @DisplayName("the scan finds the module migrations (at least BC-02 taxonomy V1__baseline)")
  void scan_finds_module_migrations() {
    assertThat(rules.moduleMigrations())
        .contains(
            "src/modules/taxonomy/infrastructure/src/main/resources/db/migration/taxonomy/"
                + "V1__baseline.sql");
  }

  @Test
  void R22_migration_location() {
    assertThat(rules.r22MigrationLocation()).isEmpty();
  }

  @Test
  void R23_no_cross_schema_references_in_sql() {
    assertThat(rules.r23NoCrossSchemaReferences()).isEmpty();
  }
}
