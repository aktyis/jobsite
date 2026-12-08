package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.buildingblocks.infrastructure.ModuleFlywayMigrator;
import org.jobsite.host.JobSiteApplication;
import org.jobsite.system.support.SystemTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.ResponseEntity;

/** S1 — the real host boots with all three wave-1 modules on one context and one datasource. */
class HostBootSystemTest extends SystemTest {

  private static final List<String> WAVE_1 =
      List.of("identity-access", "taxonomy", "document-language");

  @Autowired ApplicationContext context;
  @Autowired ModuleFlywayMigrator migrator;
  @LocalManagementPort int managementPort;

  @Test
  @DisplayName(
      "T-SYS-01 the JobSiteApplication context holds every wave-1 module configuration, exactly one DataSource, and the migrator covers the three module schemas")
  void oneContextOneDataSource() {
    assertThat(context.getBeansOfType(JobSiteApplication.class)).hasSize(1);
    assertThat(context.getBeansOfType(DataSource.class)).hasSize(1);
    assertThat(
            context.getBean(
                org.jobsite.identityaccess.infrastructure.config.IdentityAccessModuleConfiguration
                    .class))
        .isNotNull();
    assertThat(
            context.getBean(
                org.jobsite.taxonomy.infrastructure.config.TaxonomyModuleConfiguration.class))
        .isNotNull();
    assertThat(
            context.getBean(
                org.jobsite.documentlanguage.infrastructure.config
                    .DocumentLanguageModuleConfiguration.class))
        .isNotNull();
    assertThat(migrator.modules().stream().map(ModuleDescriptor::id).map(ModuleId::folder))
        .containsAll(WAVE_1);
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"identity_access", "taxonomy", "document_language"})
  @DisplayName(
      "T-SYS-02 each wave-1 schema is migrated by its own Flyway run: history table with only successful migrations (kernel V0_1 included), outbox and inbox present")
  void schemaMigrated(String schema) {
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.tables WHERE table_schema = ?"
                    + " AND table_name IN ('flyway_schema_history', 'outbox', 'inbox')",
                schema))
        .isEqualTo(3);
    assertThat(count("SELECT count(*) FROM " + schema + ".flyway_schema_history WHERE success"))
        .isGreaterThan(1);
    assertThat(count("SELECT count(*) FROM " + schema + ".flyway_schema_history WHERE NOT success"))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM " + schema + ".flyway_schema_history WHERE version = '0.1'"))
        .as("kernel outbox/inbox migration in %s", schema)
        .isOne();
  }

  @Test
  @DisplayName("T-SYS-03 actuator health, liveness and readiness are UP on the management port")
  void healthUp() throws Exception {
    String base = "http://localhost:" + managementPort + "/actuator/health";
    ResponseEntity<String> health = http.getForEntity(base, String.class);
    assertThat(health.getStatusCode().value()).as(health.getBody()).isEqualTo(200);
    JsonNode body = json.readTree(health.getBody());
    assertThat(body.path("status").asText()).isEqualTo("UP");

    for (String probe : List.of("/liveness", "/readiness")) {
      ResponseEntity<String> r = http.getForEntity(base + probe, String.class);
      assertThat(r.getStatusCode().value()).as(probe + " " + r.getBody()).isEqualTo(200);
      assertThat(json.readTree(r.getBody()).path("status").asText()).isEqualTo("UP");
    }
  }
}
