package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.contracts.api.SkillSearchOptions;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 — the real (PostgreSQL, trigram) skill read side behind {@code TaxonomyReader} (INV-05;
 * AC-02, AC-04; DoD-4 performance).
 */
class SkillSearchIT extends TaxonomyIntegrationTest {

  private static final SkillSearchOptions ACTIVE_ONLY = new SkillSearchOptions(20, false, null);
  private static final SkillSearchOptions WITH_RETIRED = new SkillSearchOptions(20, true, null);

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  private static SkillCode skill(String code) {
    return new SkillCode(code);
  }

  private void givenWeldingPublished() {
    givenProposedSkill("I07-WELD", "لحام", "Welding", en("arc welding"), ar("لحام كهربائي"));
    givenProposedSkill("I07-WELD-2", "لحام بالقوس", "Arc welding");
    givenProposedSkill("I07-PM", "إدارة  المشاريع", "Project management");
    givenProposedSkill("I07-XL", "جداول البيانات", "Spreadsheets", en("excel"));
    givenPublished();
  }

  @Test
  @DisplayName(
      "T-BC02-I07 AC-BC02-02 searching 10,000 skills by a 3-letter Arabic prefix answers in < 200 ms, backed by trigram indexes")
  void searchPerformance() {
    jdbc.sql(
            "INSERT INTO taxonomy.skill (skill_code, label_ar, label_en, label_ar_norm,"
                + " label_en_norm, skill_type, status, introduced_in_version,"
                + " last_changed_in_version, version)"
                + " SELECT 'I07-' || i, w || ' رقم ' || i, 'Skill number ' || i,"
                + " w || ' رقم ' || i, 'skill number ' || i, 'HARD', 'ACTIVE', 1, 1, 0"
                + " FROM generate_series(1, 10000) AS i,"
                + " LATERAL (SELECT (ARRAY['تصميم', 'تسويق', 'محاسب'])[i % 3 + 1] AS w) words")
        .update();
    jdbc.sql("ANALYZE taxonomy.skill").update();
    jdbc.sql("ANALYZE taxonomy.skill_synonym").update();

    for (int i = 0; i < 2; i++) {
      reader.searchSkills("تصم", Language.AR, ACTIVE_ONLY); // warm-up
    }
    List<Long> millis = new ArrayList<>();
    List<SkillView> hits = List.of();
    for (int i = 0; i < 5; i++) {
      long start = System.nanoTime();
      hits = reader.searchSkills("تصم", Language.AR, ACTIVE_ONLY);
      millis.add((System.nanoTime() - start) / 1_000_000);
    }
    Collections.sort(millis);

    assertThat(hits).isNotEmpty().hasSizeLessThanOrEqualTo(20);
    assertThat(hits).allSatisfy(s -> assertThat(s.labelAr()).startsWith("تصميم"));
    assertThat(millis.get(2)).as("median of 5 runs in ms: %s", millis).isLessThan(200L);
    assertThat(
            jdbc.sql(
                    "SELECT indexdef FROM pg_indexes WHERE schemaname = 'taxonomy'"
                        + " AND indexdef ILIKE '%gin_trgm_ops%'")
                .query(String.class)
                .list())
        .anySatisfy(d -> assertThat(d).contains("label_ar_norm"))
        .anySatisfy(d -> assertThat(d).contains("label_en_norm"))
        .anySatisfy(d -> assertThat(d).contains("skill_synonym").contains("normalized_term"));
    String plan =
        new org.springframework.transaction.support.TransactionTemplate(transactions)
            .execute(tx -> {
              jdbc.sql("SET LOCAL enable_seqscan = off").update();
              return String.join(
                  "\n",
                  jdbc.sql(
                          "EXPLAIN SELECT skill_code FROM taxonomy.skill"
                              + " WHERE label_ar_norm LIKE '%تصم%'")
                      .query(String.class)
                      .list());
            });
    assertThat(plan)
        .as("a trigram index serves a 3-letter infix LIKE")
        .contains("Bitmap Index Scan");
  }

  @Test
  @DisplayName(
      "T-BC02-A05 AC-BC02-02 searchSkills finds Welding / لحام by Arabic label and by English prefix, with both labels and synonyms")
  void searchArabicAndEnglish() {
    givenWeldingPublished();

    List<SkillView> arabic = reader.searchSkills("لحام", Language.AR, ACTIVE_ONLY);
    List<SkillView> english = reader.searchSkills("weld", Language.EN, ACTIVE_ONLY);

    assertThat(arabic).extracting(SkillView::code).contains(skill("I07-WELD"));
    assertThat(english).extracting(SkillView::code).contains(skill("I07-WELD"));
    SkillView hit =
        english.stream().filter(s -> s.code().equals(skill("I07-WELD"))).findFirst().orElseThrow();
    assertThat(hit.labelAr()).isEqualTo("لحام");
    assertThat(hit.labelEn()).isEqualTo("Welding");
    assertThat(hit.synonyms()).containsExactlyInAnyOrder(en("arc welding"), ar("لحام كهربائي"));
  }

  @Test
  @DisplayName(
      "AC-BC02-02 a skill is found through a synonym, and Arabic variants (اداره / إدارة) are normalized")
  void synonymAndArabicVariants() {
    givenWeldingPublished();

    assertThat(reader.searchSkills("excel", Language.EN, ACTIVE_ONLY))
        .extracting(SkillView::code)
        .containsExactly(skill("I07-XL"));
    assertThat(reader.searchSkills("اداره المشاريع", Language.AR, ACTIVE_ONLY))
        .extracting(SkillView::code)
        .containsExactly(skill("I07-PM"));
    assertThat(reader.findSkillsByTerm("اداره المشاريع", Language.AR))
        .extracting(SkillView::code)
        .containsExactly(skill("I07-PM"));
    assertThat(reader.findSkillsByTerm("Arc Welding", Language.EN))
        .extracting(SkillView::code)
        .containsExactlyInAnyOrder(skill("I07-WELD"), skill("I07-WELD-2"));
  }

  @Test
  @DisplayName(
      "T-BC02-A04 AC-BC02-04 after a published retire, search and findSkillsByTerm exclude the skill unless includeRetired; findSkill returns RETIRED + replacedBy")
  void retiredSkill() {
    givenWeldingPublished();
    Result<ProposedChangeId> retire =
        commandBus.send(
            new ProposeRetireCommand(TaxonomyItemType.SKILL, "I07-WELD", "I07-WELD-2", ADMIN));
    assertThat(retire.isSuccess()).as(describe(retire)).isTrue();
    givenPublished();

    SkillView retired = reader.findSkill(skill("I07-WELD")).orElseThrow();
    assertThat(retired.status()).isEqualTo(TaxonomyItemStatus.RETIRED);
    assertThat(retired.replacedBy()).isEqualTo(skill("I07-WELD-2"));
    assertThat(retired.labelEn()).isEqualTo("Welding");
    assertThat(reader.searchSkills("welding", Language.EN, ACTIVE_ONLY))
        .extracting(SkillView::code)
        .containsExactly(skill("I07-WELD-2"));
    assertThat(reader.searchSkills("welding", Language.EN, WITH_RETIRED))
        .extracting(SkillView::code)
        .containsExactlyInAnyOrder(skill("I07-WELD"), skill("I07-WELD-2"));
    assertThat(reader.findSkillsByTerm("arc welding", Language.EN))
        .extracting(SkillView::code)
        .containsExactly(skill("I07-WELD-2"));
    assertThat(reader.findSkills(List.of(skill("I07-WELD"), skill("nope"))))
        .extracting(SkillView::code)
        .containsExactly(skill("I07-WELD"));
    assertThat(
            count(
                "SELECT count(*) FROM taxonomy.skill_synonym WHERE skill_code = 'I07-WELD' AND active"))
        .as("a retired skill's synonyms are no longer active (ux_synonym_active)")
        .isZero();
  }

  @Test
  @DisplayName(
      "AC-BC02-07 INV-BC02-11 a proposed skill is invisible to every reader method until published")
  void proposalsInvisible() {
    givenProposedSkill("I07-DRAFT", "مسودة", "Draftsmanship", en("drafting"));

    assertThat(reader.findSkill(skill("I07-DRAFT"))).isEmpty();
    assertThat(reader.searchSkills("draft", Language.EN, WITH_RETIRED)).isEmpty();
    assertThat(reader.findSkillsByTerm("drafting", Language.EN)).isEmpty();
    assertThat(count("SELECT count(*) FROM taxonomy.skill WHERE skill_code = 'I07-DRAFT'"))
        .isZero();
  }
}
