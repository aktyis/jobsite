package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.query.SearchOccupations;
import org.jobsite.taxonomy.application.query.SearchSkills;
import org.jobsite.taxonomy.application.query.SearchTrainingPrograms;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Slices S5, S6 — search queries SearchSkills / SearchOccupations / SearchTrainingPrograms (§10)
 * and TAXONOMY_INVALID_QUERY = search text blank after trim or longer than 100 characters
 * (questions.md §O Q-BC02-T02; AC-02).
 */
@Tag("BC-02")
class SearchQueryAcceptanceTest {

  private static final String CHARS_101 = "a".repeat(101);

  private final TaxonomyHarness tax = new TaxonomyHarness();

  @ParameterizedTest(name = "q = \"{0}\"")
  @ValueSource(strings = {"", " ", "   \t "})
  @DisplayName("AC-BC02-02 SearchSkills with a blank query fails TAXONOMY_INVALID_QUERY")
  void blankSkillQuery(String q) {
    assertFailure(
        tax.bus.ask(new SearchSkills(q, Language.EN, 20, false)), "TAXONOMY_INVALID_QUERY");
  }

  @Test
  @DisplayName("AC-BC02-02 SearchSkills with a null query fails TAXONOMY_INVALID_QUERY")
  void nullSkillQuery() {
    assertFailure(
        tax.bus.ask(new SearchSkills(null, Language.EN, 20, false)), "TAXONOMY_INVALID_QUERY");
  }

  @Test
  @DisplayName(
      "AC-BC02-02 SearchSkills with more than 100 characters fails TAXONOMY_INVALID_QUERY; exactly 100 is accepted")
  void skillQueryLength() {
    assertFailure(
        tax.bus.ask(new SearchSkills(CHARS_101, Language.EN, 20, false)), "TAXONOMY_INVALID_QUERY");
    assertThat(
            assertSuccess(tax.bus.ask(new SearchSkills("a".repeat(100), Language.EN, 20, false))))
        .isEmpty();
  }

  @Test
  @DisplayName("AC-BC02-02 a query padded with spaces up to 101 characters is trimmed and accepted")
  void lengthCountsAfterTrim() {
    assertSuccess(tax.bus.ask(new SearchSkills("  weld" + " ".repeat(95), Language.EN, 20, false)));
  }

  @Test
  @DisplayName("AC-BC02-02 SearchSkills returns published matches with both labels")
  void searchSkillsQuery() {
    tax.givenProposedSkill("S-WELD", "لحام", "Welding");
    tax.givenPublished();

    List<SkillView> hits =
        assertSuccess(tax.bus.ask(new SearchSkills("weld", Language.EN, 20, false)));

    assertThat(hits)
        .singleElement()
        .satisfies(s -> {
          assertThat(s.code()).isEqualTo(new SkillCode("S-WELD"));
          assertThat(s.labelAr()).isEqualTo("لحام");
          assertThat(s.labelEn()).isEqualTo("Welding");
        });
  }

  @Test
  @DisplayName(
      "AC-BC02-02 SearchOccupations and SearchTrainingPrograms reject blank and over-long queries with TAXONOMY_INVALID_QUERY")
  void occupationAndTrainingQueries() {
    assertFailure(
        tax.bus.ask(new SearchOccupations(" ", Language.AR, 20, false)), "TAXONOMY_INVALID_QUERY");
    assertFailure(
        tax.bus.ask(new SearchOccupations(CHARS_101, Language.AR, 20, false)),
        "TAXONOMY_INVALID_QUERY");
    assertFailure(
        tax.bus.ask(new SearchTrainingPrograms("", Language.EN, 20, false)),
        "TAXONOMY_INVALID_QUERY");
    assertFailure(
        tax.bus.ask(new SearchTrainingPrograms(CHARS_101, Language.EN, 20, false)),
        "TAXONOMY_INVALID_QUERY");
    assertSuccess(tax.bus.ask(new SearchOccupations("لحام", Language.AR, 20, false)));
    assertSuccess(tax.bus.ask(new SearchTrainingPrograms("course", Language.EN, 20, false)));
  }
}
