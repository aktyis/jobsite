package org.jobsite.partnerintegration.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.jobsite.partnerintegration.integration.support.PartnerIntegrationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slices S1/S4/S6 — Flyway schema {@code partner_integration} (package §11; Q-BC08-P05 kernel
 * outbox/inbox, Q-BC08-P09 {@code uq_import_run_one_running}). Raw inserts use the package §11
 * columns only.
 */
class SchemaIT extends PartnerIntegrationIntegrationTest {

  private static final String INSERT_PARTNER =
      "INSERT INTO partner_integration.partner_job_site (id, organization_name, website,"
          + " contact_name, contact_email, contact_phone, contact_user_account_id, mol_recommended,"
          + " status, registered_at, version) VALUES (?, 'Raw Org', ?, 'Raw Contact',"
          + " 'raw@contact.test', NULL, ?, false, 'REGISTERED', now(), 0)";

  private static final String INSERT_MAPPING =
      "INSERT INTO partner_integration.data_mapping_version (partner_id, version, state, saved_at)"
          + " VALUES (?, ?, ?, now())";

  private static final String INSERT_RUN =
      "INSERT INTO partner_integration.import_run (id, partner_id, started_by, file_name, status,"
          + " queued_at, started_at) VALUES (?, ?, ?, 'raw.csv', ?, now(), now())";

  private List<String> tables() {
    return jdbc.sql(
            "SELECT table_name FROM information_schema.tables"
                + " WHERE table_schema = 'partner_integration'")
        .query(String.class)
        .list();
  }

  private List<String> indexes() {
    return jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'partner_integration'")
        .query(String.class)
        .list();
  }

  private String indexDef(String name) {
    return jdbc.sql(
            "SELECT indexdef FROM pg_indexes WHERE schemaname = 'partner_integration'"
                + " AND indexname = :n")
        .param("n", name)
        .query(String.class)
        .single();
  }

  private String columnType(String table, String column) {
    return jdbc.sql(
            "SELECT data_type FROM information_schema.columns WHERE table_schema ="
                + " 'partner_integration' AND table_name = :t AND column_name = :c")
        .param("t", table)
        .param("c", column)
        .query(String.class)
        .optional()
        .orElse(null);
  }

  private UUID rawPartner() {
    UUID id = UUID.randomUUID();
    jdbc.sql(INSERT_PARTNER)
        .param(1, id)
        .param(2, "https://raw-" + id + ".ps")
        .param(3, UUID.randomUUID())
        .update();
    return id;
  }

  @Test
  @DisplayName(
      "T-BC08-I01 Flyway V1: schema partner_integration with every §11 table, the kernel outbox and inbox (Q-BC08-P05), the named unique / partial indexes incl. uq_import_run_one_running (Q-BC08-P09)")
  void schemaAndIndexes() {
    assertThat(tables())
        .contains(
            "partner_job_site",
            "data_mapping_version",
            "field_mapping",
            "external_job_reference",
            "import_run",
            "import_row_error",
            "outbox",
            "inbox");
    assertThat(indexes())
        .contains(
            "uq_partner_website",
            "ix_partner_status",
            "uq_partner_contact_user",
            "uq_mapping_one_active",
            "uq_mapping_one_draft",
            "ix_import_run_partner",
            "ix_import_run_queue",
            "uq_import_run_one_running");
    assertThat(indexDef("uq_partner_website")).containsIgnoringCase("UNIQUE").contains("lower");
    assertThat(indexDef("uq_partner_contact_user"))
        .containsIgnoringCase("UNIQUE")
        .contains("contact_user_account_id");
    assertThat(indexDef("uq_mapping_one_active")).containsIgnoringCase("UNIQUE").contains("ACTIVE");
    assertThat(indexDef("uq_mapping_one_draft")).containsIgnoringCase("UNIQUE").contains("DRAFT");
    assertThat(indexDef("uq_import_run_one_running"))
        .containsIgnoringCase("UNIQUE")
        .contains("RUNNING");
    assertThat(indexDef("ix_import_run_queue")).contains("QUEUED").contains("RUNNING");
  }

  @Test
  @DisplayName(
      "T-BC08-I01 §11 column types: field_mapping.transform jsonb, import_run.file_content bytea, ignore_unchanged_hash boolean, reclaim_count integer, external_job_reference.last_payload_hash, import_row_error PK (import_run_id, row_number, code)")
  void columns() {
    assertThat(columnType("field_mapping", "transform")).isEqualTo("jsonb");
    assertThat(columnType("import_run", "file_content")).isEqualTo("bytea");
    assertThat(columnType("import_run", "ignore_unchanged_hash")).isEqualTo("boolean");
    assertThat(columnType("import_run", "reclaim_count")).isEqualTo("integer");
    assertThat(columnType("external_job_reference", "last_payload_hash")).isNotNull();
    assertThat(columnType("partner_job_site", "suspension_reason")).isNotNull();
    assertThat(
            jdbc.sql(
                    "SELECT a.attname FROM pg_index i JOIN pg_attribute a ON a.attrelid = i.indrelid"
                        + " AND a.attnum = ANY(i.indkey) WHERE i.indrelid ="
                        + " 'partner_integration.import_row_error'::regclass AND i.indisprimary")
                .query(String.class)
                .list())
        .containsExactlyInAnyOrder("import_run_id", "row_number", "code");
  }

  @Test
  @DisplayName(
      "T-BC08-I01 R23 no foreign key leaves the schema; the in-schema FKs data_mapping_version -> partner_job_site, field_mapping -> data_mapping_version, import_row_error -> import_run exist")
  void foreignKeys() {
    List<String> fks =
        jdbc.sql(
                "SELECT src.relname || '->' || tgt.relname || '@' || nt.nspname FROM pg_constraint c"
                    + " JOIN pg_class src ON src.oid = c.conrelid"
                    + " JOIN pg_namespace ns ON ns.oid = src.relnamespace"
                    + " JOIN pg_class tgt ON tgt.oid = c.confrelid"
                    + " JOIN pg_namespace nt ON nt.oid = tgt.relnamespace"
                    + " WHERE c.contype = 'f' AND ns.nspname = 'partner_integration'")
            .query(String.class)
            .list();

    assertThat(fks).allSatisfy(fk -> assertThat(fk).endsWith("@partner_integration"));
    assertThat(fks)
        .contains(
            "data_mapping_version->partner_job_site@partner_integration",
            "field_mapping->data_mapping_version@partner_integration",
            "import_row_error->import_run@partner_integration");
  }

  @Test
  @DisplayName(
      "T-BC08-I03 INV-BC08-04 a second ACTIVE version for one partner via direct insert fails on uq_mapping_one_active; RETIRED versions are unlimited")
  void secondActiveRejected() {
    UUID partner = rawPartner();
    jdbc.sql(INSERT_MAPPING).param(1, partner).param(2, 1).param(3, "RETIRED").update();
    jdbc.sql(INSERT_MAPPING).param(1, partner).param(2, 2).param(3, "RETIRED").update();
    jdbc.sql(INSERT_MAPPING).param(1, partner).param(2, 3).param(3, "ACTIVE").update();

    assertThatThrownBy(() ->
            jdbc.sql(INSERT_MAPPING).param(1, partner).param(2, 4).param(3, "ACTIVE").update())
        .hasMessageContaining("uq_mapping_one_active");
    // leave no mapping-less ACTIVE version behind in the shared database (review N-7)
    jdbc.sql(
            "UPDATE partner_integration.data_mapping_version SET state = 'RETIRED' WHERE partner_id = ?")
        .param(1, partner)
        .update();
  }

  @Test
  @DisplayName("INV-BC08-09 a second DRAFT version for one partner fails on uq_mapping_one_draft")
  void secondDraftRejected() {
    UUID partner = rawPartner();
    jdbc.sql(INSERT_MAPPING).param(1, partner).param(2, 1).param(3, "DRAFT").update();

    assertThatThrownBy(
            () -> jdbc.sql(INSERT_MAPPING).param(1, partner).param(2, 2).param(3, "DRAFT").update())
        .hasMessageContaining("uq_mapping_one_draft");
  }

  @Test
  @DisplayName(
      "T-BC08-I11 INV-BC08-12 G-XQ-13 a second partner_job_site row with the same contact_user_account_id fails on uq_partner_contact_user")
  void secondContactUserRejected() {
    UUID user = UUID.randomUUID();
    jdbc.sql(INSERT_PARTNER)
        .param(1, UUID.randomUUID())
        .param(2, "https://first-" + user + ".ps")
        .param(3, user)
        .update();

    assertThatThrownBy(() ->
            jdbc.sql(INSERT_PARTNER)
                .param(1, UUID.randomUUID())
                .param(2, "https://second-" + user + ".ps")
                .param(3, user)
                .update())
        .hasMessageContaining("uq_partner_contact_user");
  }

  @Test
  @DisplayName(
      "Q-BC08-P09 a second RUNNING import_run of one partner fails on uq_import_run_one_running; QUEUED and COMPLETED runs are unlimited")
  void secondRunningRejected() {
    UUID partner = rawPartner();
    UUID by = UUID.randomUUID();
    jdbc.sql(INSERT_RUN)
        .param(1, UUID.randomUUID())
        .param(2, partner)
        .param(3, by)
        .param(4, "QUEUED")
        .update();
    jdbc.sql(INSERT_RUN)
        .param(1, UUID.randomUUID())
        .param(2, partner)
        .param(3, by)
        .param(4, "COMPLETED")
        .update();
    jdbc.sql(INSERT_RUN)
        .param(1, UUID.randomUUID())
        .param(2, partner)
        .param(3, by)
        .param(4, "RUNNING")
        .update();

    assertThatThrownBy(() ->
            jdbc.sql(INSERT_RUN)
                .param(1, UUID.randomUUID())
                .param(2, partner)
                .param(3, by)
                .param(4, "RUNNING")
                .update())
        .hasMessageContaining("uq_import_run_one_running");
    jdbc.sql("UPDATE partner_integration.import_run SET status = 'FAILED' WHERE partner_id = ?")
        .param(1, partner)
        .update();
  }
}
