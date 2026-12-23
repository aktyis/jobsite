package org.jobsite.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import org.jobsite.architecture.rules.MigrationRules;
import org.jobsite.architecture.rules.RepoRoot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Negative tests for R22/R23 on a deliberately broken repository tree ({@code
 * src/test/resources/violations/repo}, modules alpha and beta). Kept permanently: they prove the
 * migration scan bites, and that legal own-schema SQL, comments and literals are not reported.
 */
@DisplayName("Broken migrations: R22/R23 report their deliberate violations")
class MigrationBrokenSampleTest {

  private static final String ALPHA =
      "src/modules/alpha/infrastructure/src/main/resources/db/migration/alpha/";
  private static final String BETA_INFRA = "src/modules/beta/infrastructure/src/main/resources/";
  private static final String KERNEL =
      "src/building-blocks/infrastructure/src/main/resources/db/kernel/";

  private static List<String> r22;
  private static List<String> r23;

  @BeforeAll
  static void scan() {
    Path tree = RepoRoot.get().resolve("tests/architecture/src/test/resources/violations/repo");
    MigrationRules rules = MigrationRules.of(tree);
    r22 = rules.r22MigrationLocation();
    r23 = rules.r23NoCrossSchemaReferences();
  }

  @ParameterizedTest(name = "R22 reports {0}")
  @ValueSource(
      strings = {
        BETA_INFRA + "db/migration/alpha/V1__wrong_schema_dir.sql: R22 module beta must put",
        BETA_INFRA + "db/migration/beta/V0__zero_version.sql: R22 module migration must be named",
        BETA_INFRA + "db/migration/beta/create_tables.sql: R22 module migration must be named",
        BETA_INFRA + "db/migration/beta/V1__ok.sql: R22 duplicate migration version V1",
        "src/modules/beta/domain/src/main/resources/db/migration/beta/V2__in_domain.sql: R22 SQL"
            + " file outside",
        KERNEL + "V1__not_v0.sql: R22 kernel migration must be named V0_<n>"
      })
  void r22_reports(String expected) {
    assertThat(r22).as(String.join("\n", r22)).anyMatch(v -> v.startsWith(expected));
  }

  @ParameterizedTest(name = "R23 reports {0}")
  @ValueSource(
      strings = {
        ALPHA + "V1__cross_schema_fk.sql: R23 cross-schema foreign key REFERENCES beta.beta",
        ALPHA + "V2__search_path.sql: R23 uses search_path",
        ALPHA + "V3__create_schema.sql: R23 contains CREATE SCHEMA",
        ALPHA + "V4__quoted_fk.sql: R23 cross-schema foreign key REFERENCES beta.thing",
        ALPHA + "V5__cross_schema_view.sql: R23 schema-qualified identifier beta.beta",
        ALPHA + "V5__cross_schema_view.sql: R23 schema-qualified identifier public.audit",
        KERNEL + "V0_2__qualified.sql: R23 schema-qualified identifier alpha.outbox_extra"
      })
  void r23_reports(String expected) {
    assertThat(r23).as(String.join("\n", r23)).anyMatch(v -> v.startsWith(expected));
  }

  @Test
  @DisplayName("legal files (own schema, comments, literals, test resources) are not reported")
  void legal_files_are_not_reported() {
    assertThat(r22)
        .noneMatch(v -> v.contains("V6__own_schema_ok.sql"))
        .noneMatch(v -> v.contains("V0_1__outbox_inbox.sql"))
        .noneMatch(v -> v.contains("/src/test/"));
    assertThat(r23)
        .noneMatch(v -> v.contains("V6__own_schema_ok.sql"))
        .noneMatch(v -> v.contains("V0_1__outbox_inbox.sql"))
        .noneMatch(v -> v.contains("V1__ok.sql"))
        .noneMatch(v -> v.contains("/src/test/"));
  }
}
