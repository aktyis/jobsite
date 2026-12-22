package org.jobsite.cvjobanalysis.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.contracts.api.ExpandedQueryView;
import org.jobsite.cvjobanalysis.contracts.api.QueryTermView;
import org.jobsite.cvjobanalysis.integration.support.CvJobAnalysisIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S8: the {@code QueryUnderstanding} facade in infrastructure over the real adapters: the
 * view mapping (A28), the caller-bug exception (before the bus) and the 200 ms translator slice
 * (A33). The BC-03 translator is the Phase 1 stub (returns the source text) unless a test delays
 * it.
 */
class QueryUnderstandingFacadeIT extends CvJobAnalysisIntegrationTest {

  @AfterEach
  void fastTranslator() {
    translator.delay(Duration.ZERO);
  }

  private static QueryTermView term(ExpandedQueryView v, String text) {
    return v.terms().stream()
        .filter(t -> t.text().equals(text))
        .findFirst()
        .orElseThrow(() -> new AssertionError("no term '" + text + "' in " + v.terms()));
  }

  @Test
  @DisplayName(
      "T-BC09-A28 AC-BC09-13 AC-BC09-15 the view of a skill query: origin strings EXACT / SYNONYM / TRANSLATION, weights 1.0 / 0.7 / 0.7, original first, codes and kernel taxonomyVersion")
  void skillQueryView() {
    ExpandedQueryView v = queryUnderstanding.expand("Excel", Language.EN);

    assertThat(v.originalText()).isEqualTo("Excel");
    assertThat(v.language()).isEqualTo(Language.EN);
    assertThat(v.terms().get(0)).isEqualTo(new QueryTermView("Excel", Language.EN, "EXACT", 1.0));
    assertThat(term(v, "MS Excel"))
        .isEqualTo(new QueryTermView("MS Excel", Language.EN, "SYNONYM", 0.7));
    assertThat(term(v, "إكسل"))
        .isEqualTo(new QueryTermView("إكسل", Language.AR, "TRANSLATION", 0.7));
    assertThat(v.skillCodes()).containsExactly("S-EXCEL");
    assertThat(v.taxonomyVersion()).isEqualTo(taxonomy.currentVersion());
    assertThat(v.degraded()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC09-A28 AC-BC09-14 an Arabic occupation query returns its English label as a TRANSLATION term and the occupation code")
  void occupationQueryView() {
    ExpandedQueryView v = queryUnderstanding.expand("محاسب", Language.AR);

    assertThat(v.terms().get(0)).isEqualTo(new QueryTermView("محاسب", Language.AR, "EXACT", 1.0));
    assertThat(term(v, "Accountant"))
        .isEqualTo(new QueryTermView("Accountant", Language.EN, "TRANSLATION", 0.7));
    assertThat(v.occupationCodes()).containsExactly("OCC-ACCOUNTANT");
    assertThat(v.degraded()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC09-A28 a blank query and a query over 200 characters are a caller bug: IllegalArgumentException before the bus; exactly 200 characters is fine")
  void invalidInputIsACallerBug() {
    assertThatThrownBy(() -> queryUnderstanding.expand("   ", Language.EN))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> queryUnderstanding.expand("x".repeat(201), Language.EN))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(queryUnderstanding.expand("x".repeat(200), Language.EN).terms()).isNotEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A33 AC-BC09-14 INV-BC09-21 G-XQ-31 a translator that takes 400 ms is cut off at its 200 ms slice: the answer comes within the 500 ms budget with the exact and taxonomy terms and degraded = true")
  void slowTranslatorDegrades() {
    queryUnderstanding.expand("Excel", Language.EN); // warm up the executor and the lookups
    translator.delay(Duration.ofMillis(400));

    long start = System.nanoTime();
    ExpandedQueryView v = queryUnderstanding.expand("إكسل", Language.AR);
    long elapsedMs = (System.nanoTime() - start) / 1_000_000;

    assertThat(elapsedMs).as("elapsed ms").isLessThan(450);
    assertThat(v.degraded()).isTrue();
    assertThat(v.terms().get(0)).isEqualTo(new QueryTermView("إكسل", Language.AR, "EXACT", 1.0));
    assertThat(term(v, "Excel").origin()).isEqualTo("TRANSLATION");
    assertThat(v.skillCodes()).containsExactly("S-EXCEL");
  }

  @Test
  @DisplayName(
      "T-BC09-A28 AC-BC09-15 INV-BC09-21 the expansion is read-only: it writes no outbox row")
  void expandWritesNothing() {
    long before = count("SELECT count(*) FROM cv_job_analysis.outbox");

    queryUnderstanding.expand("Excel", Language.EN);
    queryUnderstanding.expand("Accountant", Language.EN);

    assertThat(count("SELECT count(*) FROM cv_job_analysis.outbox")).isEqualTo(before);
  }
}
