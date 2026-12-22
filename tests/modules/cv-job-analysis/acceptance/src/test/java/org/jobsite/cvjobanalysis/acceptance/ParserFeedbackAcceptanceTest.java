package org.jobsite.cvjobanalysis.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.acceptance.support.FakeLanguageModel.mention;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertSuccess;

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
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.cvjobanalysis.domain.model.ExtractedField;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;
import org.jobsite.cvjobanalysis.domain.model.ReviewState;
import org.jobsite.cvjobanalysis.domain.port.ParseDecision;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S3: {@code OnParsedInformationCorrectedRecordFeedback} (#5) -> {@code RecordParseDecisions}
 * (AC-BC09-08).
 */
@Tag("BC-09")
class ParserFeedbackAcceptanceTest {

  private final CvJobAnalysisHarness h = new CvJobAnalysisHarness();
  private final JobSeekerId seeker = h.newSeeker();

  private Cv threeFieldCv() {
    Cv cv =
        h.givenCv(
            Language.EN,
            mention(FieldSection.SKILL, "Excell", 60),
            mention(FieldSection.EDUCATION, "BSc Accounting", 85),
            mention(FieldSection.PERSONAL, "Unknown Person", 90));
    h.upload(seeker, cv);
    return cv;
  }

  private static ExtractedField field(ParsedResume p, UUID fieldId) {
    return p.extractedFields().stream()
        .filter(f -> f.id().value().equals(fieldId))
        .findFirst()
        .orElseThrow();
  }

  private List<UUID> fieldIds(Cv cv) {
    return h.fields(h.parsed(cv).id()).stream().map(ExtractedFieldView::fieldId).toList();
  }

  @Test
  @DisplayName(
      "T-BC09-A10 AC-BC09-08 FR-84 corrected / accepted / rejected decisions are recorded next to the unchanged original value and confidence")
  void recordsThreeDecisions() {
    Cv cv = threeFieldCv();
    List<UUID> ids = fieldIds(cv);
    h.seekerProfiles.decisions(
        seeker,
        cv.resumeId(),
        new ParseDecision(ids.get(0), "CORRECTED", "Microsoft Excel"),
        new ParseDecision(ids.get(1), "ACCEPTED", null),
        new ParseDecision(ids.get(2), "REJECTED", null));

    Result<Void> r =
        h.deliver(
            CvJobAnalysisHarness.ON_CORRECTED_FEEDBACK, h.corrected(seeker, cv.resumeId(), ids));

    assertSuccess(r);
    ParsedResume p = h.parsed(cv);
    ExtractedField corrected = field(p, ids.get(0));
    assertThat(corrected.reviewState()).isEqualTo(ReviewState.CORRECTED);
    assertThat(corrected.correction().correctedValue()).isEqualTo("Microsoft Excel");
    assertThat(corrected.rawValue()).as("INV-BC09-04").isEqualTo("Excell");
    assertThat(corrected.confidence().value()).isEqualTo(60);
    assertThat(field(p, ids.get(1)).reviewState()).isEqualTo(ReviewState.ACCEPTED);
    assertThat(field(p, ids.get(2)).reviewState()).isEqualTo(ReviewState.REJECTED);
    assertThat(field(p, ids.get(1)).correction()).isNull();
    assertThat(h.published(ResumeParsed.class)).as("no new integration event").hasSize(1);
    assertThat(h.events.events()).hasSize(1);
  }

  @Test
  @DisplayName("T-BC09-A10 AC-BC09-08 recording the same decisions again is idempotent")
  void recordingIsIdempotent() {
    Cv cv = threeFieldCv();
    List<UUID> ids = fieldIds(cv);
    h.seekerProfiles.decisions(
        seeker, cv.resumeId(), new ParseDecision(ids.get(0), "CORRECTED", "Microsoft Excel"));
    var event = h.corrected(seeker, cv.resumeId(), List.of(ids.get(0)));
    assertSuccess(h.deliver(CvJobAnalysisHarness.ON_CORRECTED_FEEDBACK, event));

    assertSuccess(
        h.deliver(
            CvJobAnalysisHarness.ON_CORRECTED_FEEDBACK,
            h.corrected(seeker, cv.resumeId(), List.of(ids.get(0)))));

    ExtractedField f = field(h.parsed(cv), ids.get(0));
    assertThat(f.reviewState()).isEqualTo(ReviewState.CORRECTED);
    assertThat(f.correction().correctedValue()).isEqualTo("Microsoft Excel");
  }

  @Test
  @DisplayName(
      "T-BC09-A11 AC-BC09-08 decisions for a resume that has no ParsedResume are REJECTED with PARSED_RESUME_NOT_FOUND")
  void decisionsWithoutParsedResume() {
    UUID resume = UUID.randomUUID();
    h.seekerProfiles.decisions(
        seeker, resume, new ParseDecision(UUID.randomUUID(), "ACCEPTED", null));

    Result<Void> r =
        h.deliver(
            CvJobAnalysisHarness.ON_CORRECTED_FEEDBACK,
            h.corrected(seeker, resume, List.of(UUID.randomUUID())));

    assertFailure(r, "CV_JOB_ANALYSIS_PARSED_RESUME_NOT_FOUND", ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "T-BC09-A34 AC-BC09-08 an entry with an unknown decision is skipped with a WARN (no values), the valid entry is recorded")
  void unknownDecisionIsSkipped() {
    Cv cv = threeFieldCv();
    List<UUID> ids = fieldIds(cv);
    h.seekerProfiles.decisions(
        seeker,
        cv.resumeId(),
        new ParseDecision(ids.get(1), "MAYBE", null),
        new ParseDecision(ids.get(0), "CORRECTED", "Microsoft Excel"));

    try (LogCapture log = new LogCapture()) {
      Result<Void> r =
          h.deliver(
              CvJobAnalysisHarness.ON_CORRECTED_FEEDBACK, h.corrected(seeker, cv.resumeId(), ids));

      assertSuccess(r);
      assertThat(log.texts()).anyMatch(t -> t.startsWith("WARN"));
      assertThat(log.texts()).noneMatch(t -> t.contains("Microsoft Excel"));
    }
    ParsedResume p = h.parsed(cv);
    assertThat(field(p, ids.get(0)).reviewState()).isEqualTo(ReviewState.CORRECTED);
    assertThat(field(p, ids.get(1)).reviewState()).isEqualTo(ReviewState.SUGGESTED);
  }

  @Test
  @DisplayName(
      "T-BC09-A36 INV-BC09-26 AC-BC09-08 no decisions = the CV was replaced: success, nothing recorded, no re-parse, no value logged")
  void staleEventIsASuccessfulNoOp() {
    Cv cv = threeFieldCv();
    List<UUID> ids = fieldIds(cv);
    int extractions = h.extractor.calls();

    try (LogCapture log = new LogCapture()) {
      Result<Void> r =
          h.deliver(
              CvJobAnalysisHarness.ON_CORRECTED_FEEDBACK, h.corrected(seeker, cv.resumeId(), ids));

      assertSuccess(r);
      assertThat(log.texts())
          .anyMatch(t ->
              t.startsWith("INFO")
                  && t.contains(seeker.toString())
                  && t.contains(cv.resumeId().toString()));
      assertThat(log.texts()).noneMatch(t -> t.contains("Excell") || t.contains("Unknown Person"));
    }
    ParsedResume p = h.parsed(cv);
    assertThat(p.extractedFields())
        .extracting(ExtractedField::reviewState)
        .containsOnly(ReviewState.SUGGESTED);
    assertThat(h.extractor.calls()).as("no ParseResume sent").isEqualTo(extractions);
    assertThat(h.events.events()).hasSize(1);
  }
}
