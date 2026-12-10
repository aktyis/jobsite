package org.jobsite.content.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.jobsite.content.integration.support.ContentIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T-BC06-I01 — Flyway V1 with db/kernel: schema {@code content} holds help feedback only (package
 * §11, G-XQ-22), no user column (INV-11), no cross-schema foreign key.
 */
class SchemaIT extends ContentIntegrationTest {

  @Test
  @DisplayName(
      "T-BC06-I01 schema content has exactly help_feedback, outbox and inbox (no content tables); no failed migration")
  void tables() {
    List<String> tables =
        jdbc.sql(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'content'"
                    + " AND table_name <> 'flyway_schema_history'")
            .query(String.class)
            .list();

    assertThat(tables).containsExactlyInAnyOrder("help_feedback", "outbox", "inbox");
    assertThat(count("SELECT count(*) FROM content.flyway_schema_history WHERE success = false"))
        .isZero();
    assertThat(
            count("SELECT count(*) FROM content.flyway_schema_history WHERE version IS NOT NULL"))
        .as("db/kernel V0_1 + V1__content_init")
        .isGreaterThanOrEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC06-I01 INV-11 help_feedback has exactly the §11 columns and types; no user identifier column")
  void columns() {
    List<Map<String, Object>> cols =
        jdbc.sql(
                "SELECT column_name, data_type, is_nullable, character_maximum_length"
                    + " FROM information_schema.columns"
                    + " WHERE table_schema = 'content' AND table_name = 'help_feedback'")
            .query()
            .listOfRows();

    assertThat(cols)
        .extracting(c ->
            c.get("column_name")
                + " "
                + c.get("data_type")
                + " "
                + c.get("is_nullable")
                + " "
                + c.get("character_maximum_length"))
        .containsExactlyInAnyOrder(
            "feedback_id uuid NO null",
            "help_article_ref character varying NO 128",
            "helpful boolean NO null",
            "comment character varying YES 500",
            "comment_language character YES 2",
            "submitted_at timestamp with time zone NO null");
    assertThat(cols)
        .extracting(c -> c.get("column_name").toString())
        .noneMatch(n -> n.contains("user") || n.contains("account") || n.contains("seeker"));
  }

  @Test
  @DisplayName(
      "T-BC06-I01 primary key feedback_id and index ix_feedback_article_time (ref, submitted_at desc)")
  void keys() {
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.table_constraints tc"
                    + " JOIN information_schema.key_column_usage k"
                    + " ON k.constraint_name = tc.constraint_name AND k.table_schema = tc.table_schema"
                    + " WHERE tc.table_schema = 'content' AND tc.table_name = 'help_feedback'"
                    + " AND tc.constraint_type = 'PRIMARY KEY' AND k.column_name = 'feedback_id'"))
        .isOne();
    String indexDef =
        jdbc.sql(
                "SELECT indexdef FROM pg_indexes WHERE schemaname = 'content'"
                    + " AND indexname = 'ix_feedback_article_time'")
            .query(String.class)
            .single();
    assertThat(indexDef).contains("help_article_ref, submitted_at DESC");
  }

  @Test
  @DisplayName("T-BC06-I01 R23 no foreign key of schema content references another schema")
  void noCrossSchemaForeignKeys() {
    long crossSchema =
        count(
            "SELECT count(*) FROM pg_constraint c"
                + " JOIN pg_class src ON src.oid = c.conrelid"
                + " JOIN pg_namespace sn ON sn.oid = src.relnamespace"
                + " JOIN pg_class dst ON dst.oid = c.confrelid"
                + " JOIN pg_namespace dn ON dn.oid = dst.relnamespace"
                + " WHERE c.contype = 'f' AND (sn.nspname = 'content') <> (dn.nspname = 'content')");
    assertThat(crossSchema).isZero();
  }
}
