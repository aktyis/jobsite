package org.jobsite.cvjobanalysis.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertSuccess;

import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.acceptance.support.Codes;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness;
import org.jobsite.cvjobanalysis.domain.model.ExpandedQuery;
import org.jobsite.cvjobanalysis.domain.model.QueryTerm;
import org.jobsite.cvjobanalysis.domain.model.TermOrigin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S8: {@code ExpandQuery} behind {@code QueryUnderstanding} (AC-BC09-13, 14, 15). The facade
 * mapping (origin strings, IllegalArgumentException) and the 200 ms translator slice live in
 * infrastructure and are tested in the integration project (T-BC09-A28 mapping, A33).
 */
@Tag("BC-09")
class QueryExpansionAcceptanceTest {

  private final CvJobAnalysisHarness h = new CvJobAnalysisHarness();

  private static QueryTerm term(ExpandedQuery q, String text) {
    return q.terms().stream()
        .filter(t -> t.text().equals(text))
        .findFirst()
        .orElseThrow(() -> new AssertionError("no term '" + text + "' in " + q.terms()));
  }

  @Test
  @DisplayName(
      "T-BC09-A28 AC-BC09-13 AC-BC09-15 US-21 AC1 'bookkeeper' expands to the occupation 'Accountant' (SYNONYM) and its Arabic label (TRANSLATION); the original is first with weight 1.0")
  void synonymAndCrossLanguageTerms() {
    var r = h.expand("bookkeeper", Language.EN);

    ExpandedQuery q = assertSuccess(r);
    assertThat(q.originalText()).isEqualTo("bookkeeper");
    assertThat(q.language()).isEqualTo(Language.EN);
    QueryTerm first = q.terms().get(0);
    assertThat(first.text()).isEqualTo("bookkeeper");
    assertThat(first.origin()).isEqualTo(TermOrigin.EXACT);
    assertThat(first.weight()).isEqualTo(1.0);
    assertThat(first.language()).isEqualTo(Language.EN);
    QueryTerm synonym = term(q, "Accountant");
    assertThat(synonym.origin()).isEqualTo(TermOrigin.SYNONYM);
    assertThat(synonym.weight()).isEqualTo(0.7);
    assertThat(synonym.language()).isEqualTo(Language.EN);
    QueryTerm arabic = term(q, "محاسب");
    assertThat(arabic.origin()).isEqualTo(TermOrigin.TRANSLATION);
    assertThat(arabic.weight()).isEqualTo(0.7);
    assertThat(arabic.language()).isEqualTo(Language.AR);
    assertThat(q.occupationCodes()).containsExactly(Codes.ACCOUNTANT);
    assertThat(q.taxonomyVersion()).isEqualTo(h.taxonomy.currentVersion());
    assertThat(q.degraded()).isFalse();
    assertThat(q.terms()).extracting(QueryTerm::text).doesNotHaveDuplicates();
  }

  @Test
  @DisplayName(
      "T-BC09-A28 AC-BC09-13 a skill term brings its code, its synonyms and its other-language label")
  void skillExpansion() {
    ExpandedQuery q = assertSuccess(h.expand("Excel", Language.EN));

    assertThat(q.skillCodes()).containsExactly(Codes.EXCEL);
    assertThat(term(q, "MS Excel").origin()).isEqualTo(TermOrigin.SYNONYM);
    assertThat(term(q, "إكسل").origin()).isEqualTo(TermOrigin.TRANSLATION);
    assertThat(q.terms().get(0).origin()).isEqualTo(TermOrigin.EXACT);
  }

  @Test
  @DisplayName(
      "T-BC09-A28 AC-BC09-14 US-21 AC2 an Arabic query returns English equivalents as TRANSLATION terms: from the taxonomy labels and from the translator")
  void arabicQueryGetsEnglishTerms() {
    h.translator.translate("محاسب", "Accounts clerk");

    ExpandedQuery q = assertSuccess(h.expand("محاسب", Language.AR));

    assertThat(q.terms().get(0).text()).isEqualTo("محاسب");
    assertThat(q.terms().get(0).language()).isEqualTo(Language.AR);
    assertThat(term(q, "Accountant").origin()).isEqualTo(TermOrigin.TRANSLATION);
    assertThat(term(q, "Accountant").language()).isEqualTo(Language.EN);
    assertThat(term(q, "Accounts clerk").origin()).isEqualTo(TermOrigin.TRANSLATION);
    assertThat(term(q, "Accounts clerk").weight()).isEqualTo(0.7);
    assertThat(q.degraded()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC09-A28 AC-BC09-14 INV-BC09-21 a translator that is unavailable degrades the answer, it never fails it: EXACT + taxonomy terms, degraded = true")
  void translatorDown() {
    h.translator.unavailable();

    ExpandedQuery q = assertSuccess(h.expand("محاسب", Language.AR));

    assertThat(q.degraded()).isTrue();
    assertThat(q.terms().get(0).origin()).isEqualTo(TermOrigin.EXACT);
    assertThat(term(q, "Accountant").origin()).isEqualTo(TermOrigin.TRANSLATION);
  }

  @Test
  @DisplayName(
      "T-BC09-A28 AC-BC09-14 a translation equal to the source (the Phase 1 stub) is skipped without degrading the answer")
  void echoTranslatorIsSkipped() {
    ExpandedQuery q = assertSuccess(h.expand("محاسب", Language.AR));

    assertThat(q.degraded()).isFalse();
    assertThat(q.terms()).extracting(QueryTerm::text).doesNotHaveDuplicates();
    assertThat(q.terms().stream().filter(t -> t.text().equals("محاسب"))).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A28 AC-BC09-15 an unknown term gives just the exact term, weight 1.0, with no codes")
  void unknownTerm() {
    ExpandedQuery q = assertSuccess(h.expand("zebra wrangler", Language.EN));

    assertThat(q.terms()).hasSize(1);
    assertThat(q.terms().get(0).origin()).isEqualTo(TermOrigin.EXACT);
    assertThat(q.skillCodes()).isEmpty();
    assertThat(q.occupationCodes()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A28 a blank query and a query over 200 characters are QUERY_INVALID; exactly 200 characters is fine")
  void queryLengthBoundary() {
    assertFailure(
        h.expand("   ", Language.EN), "CV_JOB_ANALYSIS_QUERY_INVALID", ErrorKind.VALIDATION);
    assertFailure(
        h.expand("x".repeat(201), Language.EN),
        "CV_JOB_ANALYSIS_QUERY_INVALID",
        ErrorKind.VALIDATION);
    assertSuccess(h.expand("x".repeat(200), Language.EN));
  }
}
