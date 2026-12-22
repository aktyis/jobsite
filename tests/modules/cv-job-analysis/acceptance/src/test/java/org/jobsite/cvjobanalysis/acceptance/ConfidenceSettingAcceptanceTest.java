package org.jobsite.cvjobanalysis.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.acceptance.support.FakeLanguageModel.mention;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness.Cv;
import org.jobsite.cvjobanalysis.acceptance.support.LogCapture;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S2: the low-confidence threshold (#39) and the {@code ParsedResumeReader} data (AC-BC09-06,
 * 07, 22). Boundaries are asserted on both sides (PIT).
 */
@Tag("BC-09")
class ConfidenceSettingAcceptanceTest {

  private final CvJobAnalysisHarness h = new CvJobAnalysisHarness();
  private final JobSeekerId seeker = h.newSeeker();

  private List<ExtractedFieldView> parsePersonal(int... confidences) {
    var mentions = new org.jobsite.cvjobanalysis.domain.port.EntityMention[confidences.length];
    for (int i = 0; i < confidences.length; i++) {
      mentions[i] = mention(FieldSection.PERSONAL, "Value " + i, confidences[i]);
    }
    Cv cv = h.givenCv(Language.EN, mentions);
    assertSuccess(h.upload(h.newSeeker(), cv));
    return h.fields(h.parsed(cv).id());
  }

  @Test
  @DisplayName(
      "T-BC09-A08 AC-BC09-06 the default threshold is 70: 69 needs review, 70 does not (and 0 / 100)")
  void defaultThresholdBoundary() {
    List<ExtractedFieldView> f = parsePersonal(0, 69, 70, 100);

    assertThat(f)
        .extracting(ExtractedFieldView::needsReview)
        .containsExactly(true, true, false, false);
    assertThat(f).extracting(ExtractedFieldView::confidence).containsExactly(0, 69, 70, 100);
    assertThat(h.lastResumeParsed().needsReviewCount()).isEqualTo(2);
    assertThat(h.lastResumeParsed().fieldCount()).isEqualTo(4);
  }

  @Test
  @DisplayName(
      "T-BC09-A08 AC-BC09-06 a stored threshold of 80 flags a field of confidence 75, and #10 counts it")
  void storedThresholdIsUsed() {
    h.settings.saveConfidenceThreshold(80, CvJobAnalysisHarness.T0);

    List<ExtractedFieldView> f = parsePersonal(75, 80);

    assertThat(f).extracting(ExtractedFieldView::needsReview).containsExactly(true, false);
    assertThat(h.lastResumeParsed().needsReviewCount()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A09 AC-BC09-07 a valid #39 changes the threshold for later parses; an already parsed field is not re-flagged (BC09-Q10)")
  void settingChangeAppliesToLaterParses() {
    List<ExtractedFieldView> before = parsePersonal(80);
    assertThat(before.get(0).needsReview()).isFalse();

    assertSuccess(h.settingChanged(CvJobAnalysisHarness.THRESHOLD_KEY, "85"));

    assertThat(h.settings.threshold()).isEqualTo(85);
    assertThat(parsePersonal(80).get(0).needsReview()).isTrue();
    assertThat(before.get(0).needsReview())
        .as("the earlier view is stored, not recomputed")
        .isFalse();
    ParsedResumeId first = h.parsedResumes.all().get(0).id();
    assertThat(h.fields(first).get(0).needsReview()).isFalse();
  }

  @Test
  @DisplayName("T-BC09-A09 AC-BC09-07 the thresholds 0 and 100 are valid")
  void thresholdLimitsAreValid() {
    assertSuccess(h.settingChanged(CvJobAnalysisHarness.THRESHOLD_KEY, "0"));
    assertThat(h.settings.threshold()).isZero();
    h.clock.advance(Duration.ofMinutes(1));

    assertSuccess(h.settingChanged(CvJobAnalysisHarness.THRESHOLD_KEY, "100"));

    assertThat(h.settings.threshold()).isEqualTo(100);
  }

  @Test
  @DisplayName("T-BC09-A09 AC-BC09-07 a setting of another module is ignored (success, no change)")
  void otherKeysAreIgnored() {
    Result<Void> r = h.settingChanged("identity-access.session-timeout-minutes", "5");

    assertSuccess(r);
    assertThat(h.settings.threshold()).isEqualTo(70);
  }

  @Test
  @DisplayName(
      "T-BC09-A09 AC-BC09-07 an invalid value is REJECTED with INVALID_THRESHOLD, the old value is kept and the value is not logged")
  void invalidValuesAreRejected() {
    assertSuccess(h.settingChanged(CvJobAnalysisHarness.THRESHOLD_KEY, "85"));

    for (String bad : List.of("abc", "101", "-1", "", "7.5")) {
      try (LogCapture log = new LogCapture()) {
        Result<Void> r = h.settingChanged(CvJobAnalysisHarness.THRESHOLD_KEY, bad);

        assertFailure(r, "CV_JOB_ANALYSIS_INVALID_THRESHOLD", ErrorKind.VALIDATION);
        assertThat(h.settings.threshold()).as("after '%s'", bad).isEqualTo(85);
        assertThat(log.texts())
            .anyMatch(t -> t.startsWith("WARN") && t.contains(CvJobAnalysisHarness.THRESHOLD_KEY));
        if (bad.equals("abc")) {
          assertThat(log.texts()).as("free text is never logged").noneMatch(t -> t.contains("abc"));
        }
      }
    }
  }

  @Test
  @DisplayName(
      "T-BC09-A29 AC-BC09-22 G-XQ-05 ParsedResumeReader data: ordered fields with id, section, raw value, code, confidence, flag")
  void readerShowsTheStoredFields() {
    Cv cv =
        h.givenCv(
            Language.EN,
            mention(FieldSection.PERSONAL, "Layla Haddad", 90),
            mention(FieldSection.EDUCATION, "BSc Accounting", 85),
            mention(FieldSection.EXPERIENCE, "Accountant 2019-2023", 85),
            mention(FieldSection.SKILL, "Excel", 85),
            mention(FieldSection.SKILL, "Bookkeeping", 65));
    h.upload(seeker, cv);

    List<ExtractedFieldView> fields = h.fields(h.parsed(cv).id());

    assertThat(fields).hasSize(5);
    assertThat(fields)
        .extracting(ExtractedFieldView::rawValue)
        .containsExactly(
            "Layla Haddad", "BSc Accounting", "Accountant 2019-2023", "Excel", "Bookkeeping");
    assertThat(fields)
        .extracting(ExtractedFieldView::section)
        .containsExactly("PERSONAL", "EDUCATION", "EXPERIENCE", "SKILL", "SKILL");
    assertThat(fields)
        .extracting(ExtractedFieldView::normalizedValue)
        .containsExactly(null, null, null, "S-EXCEL", "S-ACCOUNTING");
    assertThat(fields)
        .extracting(ExtractedFieldView::confidence)
        .containsExactly(90, 85, 85, 85, 65);
    assertThat(fields)
        .extracting(ExtractedFieldView::needsReview)
        .containsExactly(false, false, false, false, true);
    assertThat(fields)
        .extracting(ExtractedFieldView::fieldId)
        .doesNotContainNull()
        .doesNotHaveDuplicates();
  }

  @Test
  @DisplayName("T-BC09-A30 INV-BC09-25 the reader returns nothing for an unknown parse")
  void unknownParse() {
    assertThat(h.fields(new ParsedResumeId(UUID.randomUUID()))).isEmpty();
  }

  @Test
  @DisplayName("T-BC09-A30 INV-BC09-25 the reader returns nothing for a FAILED parse")
  void failedParse() {
    Cv cv = h.givenCv(null, mention(FieldSection.SKILL, "Excel", 85));
    h.upload(seeker, cv);

    assertThat(h.fields(h.parsed(cv).id())).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A30 INV-BC09-25 AC-BC09-22 the reader returns nothing after the seeker was purged")
  void purgedSeeker() {
    Cv cv = h.givenCv(Language.EN, mention(FieldSection.PERSONAL, "Layla Haddad", 90));
    ParsedResumeId id = h.givenParsed(seeker, cv);
    assertThat(h.fields(id)).hasSize(1);

    assertSuccess(h.purge(seeker));

    assertThat(h.fields(id)).isEmpty();
  }
}
