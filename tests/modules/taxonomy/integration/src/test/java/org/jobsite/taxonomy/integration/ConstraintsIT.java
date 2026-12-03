package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Slice S2 — database backstops of INV-03 and INV-10 (§11 partial unique indexes). */
class ConstraintsIT extends TaxonomyIntegrationTest {

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  private void insertSkill(String code) {
    jdbc.sql(
            "INSERT INTO taxonomy.skill (skill_code, label_ar, label_en, label_ar_norm,"
                + " label_en_norm, skill_type, status, introduced_in_version,"
                + " last_changed_in_version, version)"
                + " VALUES (:c, 'مهارة', 'Skill', 'مهاره', 'skill', 'HARD', 'ACTIVE', 1, 1, 0)")
        .param("c", code)
        .update();
  }

  private void insertSynonym(String code, String term, boolean active) {
    jdbc.sql(
            "INSERT INTO taxonomy.skill_synonym (skill_code, language, term, normalized_term, active)"
                + " VALUES (:c, 'EN', :t, :n, :a)")
        .param("c", code)
        .param("t", term)
        .param("n", term.trim().toLowerCase(java.util.Locale.ROOT))
        .param("a", active)
        .update();
  }

  private void insertChangeSet(String status) {
    jdbc.sql(
            "INSERT INTO taxonomy.taxonomy_change_set (change_set_id, status, opened_at, version)"
                + " VALUES (:id, :s, now(), 0)")
        .param("id", UUID.randomUUID())
        .param("s", status)
        .update();
  }

  @Test
  @DisplayName(
      "T-BC02-I05 AC-BC02-11 two ACTIVE synonyms with the same (language, normalized_term) violate ux_synonym_active")
  void activeSynonymUnique() {
    insertSkill("I05-A");
    insertSkill("I05-B");
    insertSynonym("I05-A", "excel", true);

    assertThatThrownBy(() -> insertSynonym("I05-B", "Excel", true))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("ux_synonym_active");
  }

  @Test
  @DisplayName(
      "T-BC02-I05 AC-BC02-11 an inactive (retired) synonym does not block the same term on an active skill")
  void inactiveSynonymAllowed() {
    insertSkill("I05-C");
    insertSkill("I05-D");
    insertSynonym("I05-C", "word", false);

    assertThatCode(() -> insertSynonym("I05-D", "word", true)).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("T-BC02-I06 INV-BC02-10 a second OPEN change set violates ux_change_set_open")
  void oneOpenChangeSet() {
    insertChangeSet("OPEN");

    assertThatThrownBy(() -> insertChangeSet("OPEN"))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("ux_change_set_open");
    assertThatCode(() -> insertChangeSet("PUBLISHED")).doesNotThrowAnyException();
    assertThat(count("SELECT count(*) FROM taxonomy.taxonomy_change_set WHERE status = 'OPEN'"))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC02-I06 INV-BC02-10 two proposals for the same (change set, item type, code) violate ux_proposal_item")
  void oneProposalPerItem() {
    UUID cs = UUID.randomUUID();
    jdbc.sql(
            "INSERT INTO taxonomy.taxonomy_change_set (change_set_id, status, opened_at, version)"
                + " VALUES (:id, 'OPEN', now(), 0)")
        .param("id", cs)
        .update();
    String insert =
        "INSERT INTO taxonomy.proposed_change (proposal_id, change_set_id, item_type, item_code,"
            + " change_type, data, proposed_by, proposed_at, seq)"
            + " VALUES (:p, :cs, 'SKILL', 'S1', :t, '{}'::jsonb, :by, now(), :seq)";
    jdbc.sql(insert)
        .param("p", UUID.randomUUID())
        .param("cs", cs)
        .param("t", "ADDED")
        .param("by", UUID.randomUUID())
        .param("seq", 1)
        .update();

    assertThatThrownBy(() ->
            jdbc.sql(insert)
                .param("p", UUID.randomUUID())
                .param("cs", cs)
                .param("t", "RENAMED")
                .param("by", UUID.randomUUID())
                .param("seq", 2)
                .update())
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("ux_proposal_item");
  }
}
