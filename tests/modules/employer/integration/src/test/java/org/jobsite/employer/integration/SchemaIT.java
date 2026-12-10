package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.jobsite.employer.integration.support.EmployerIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S1/S7 — Flyway schema {@code employer} (package §11, Q-BC05-P03, Q-BC05-P04). */
class SchemaIT extends EmployerIntegrationTest {

  private List<String> tables() {
    return jdbc.sql(
            "SELECT table_name FROM information_schema.tables WHERE table_schema = 'employer'")
        .query(String.class)
        .list();
  }

  private List<String> indexes() {
    return jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'employer'")
        .query(String.class)
        .list();
  }

  private String indexDef(String name) {
    return jdbc.sql(
            "SELECT indexdef FROM pg_indexes WHERE schemaname = 'employer' AND indexname = :n")
        .param("n", name)
        .query(String.class)
        .single();
  }

  @Test
  @DisplayName(
      "T-BC05-I01 Flyway: schema employer with every §11 table (+ kernel outbox/inbox, Q-BC05-P04) and the named unique/partial indexes")
  void schemaAndIndexes() {
    assertThat(tables())
        .contains(
            "employer",
            "company_image",
            "company_document",
            "employer_membership",
            "membership_change",
            "verification_request",
            "verification_decision",
            "outbox",
            "inbox");
    assertThat(indexes())
        .contains(
            "uq_employer_company_id",
            "uq_employer_registration_number",
            "ix_employer_status",
            "ix_company_document_employer",
            "ix_membership_employer",
            "ix_membership_change_employer",
            "uq_verification_open",
            "ix_verification_state",
            "ix_decision_request");
    assertThat(indexDef("uq_employer_company_id")).containsIgnoringCase("UNIQUE");
    assertThat(indexDef("uq_employer_registration_number"))
        .containsIgnoringCase("UNIQUE")
        .containsIgnoringCase("registration_number IS NOT NULL");
    assertThat(indexDef("uq_verification_open"))
        .containsIgnoringCase("UNIQUE")
        .contains("AUTO_CHECK_PENDING")
        .contains("MANUAL_REVIEW")
        .contains("CONTACTED");
    assertThat(indexDef("ix_employer_status")).contains("status").contains("registered_at");
  }

  @Test
  @DisplayName(
      "T-BC05-I01 Q-BC05-P03 verification_request has claimed_until; employer_membership is keyed by user_account_id (INV-06); company_image position is limited to 0..9")
  void columnsAndConstraints() {
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.columns WHERE table_schema = 'employer'"
                    + " AND table_name = 'verification_request' AND column_name = 'claimed_until'"))
        .isOne();
    assertThat(
            jdbc.sql(
                    "SELECT a.attname FROM pg_index i JOIN pg_attribute a ON a.attrelid = i.indrelid"
                        + " AND a.attnum = ANY(i.indkey) WHERE i.indrelid = 'employer.employer_membership'::regclass"
                        + " AND i.indisprimary")
                .query(String.class)
                .list())
        .containsExactly("user_account_id");
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.columns WHERE table_schema = 'employer'"
                    + " AND table_name = 'employer' AND column_name IN"
                    + " ('last_applied_verification_request_id', 'verification_method', 'verified_at', 'status_reason')"))
        .isEqualTo(4);
    assertThat(
            jdbc.sql(
                    "SELECT pg_get_constraintdef(oid) FROM pg_constraint"
                        + " WHERE conrelid = 'employer.company_image'::regclass AND contype = 'c'")
                .query(String.class)
                .list())
        .anySatisfy(def -> assertThat(def).contains("position").contains("0").contains("9"));
  }

  @Test
  @DisplayName(
      "T-BC05-I04 INV-07 a second open verification_request for the same employer fails on uq_verification_open; a closed one is allowed")
  void secondOpenRequestRejected() {
    UUID employer = UUID.randomUUID();
    String insert =
        "INSERT INTO employer.verification_request (id, employer_id, state, opened_at, version)"
            + " VALUES (?, ?, ?, now(), 0)";
    jdbc.sql(insert)
        .param(1, UUID.randomUUID())
        .param(2, employer)
        .param(3, "MANUAL_REVIEW")
        .update();
    jdbc.sql(insert).param(1, UUID.randomUUID()).param(2, employer).param(3, "REJECTED").update();

    assertThatThrownBy(() ->
            jdbc.sql(insert)
                .param(1, UUID.randomUUID())
                .param(2, employer)
                .param(3, "AUTO_CHECK_PENDING")
                .update())
        .hasMessageContaining("uq_verification_open");
  }
}
