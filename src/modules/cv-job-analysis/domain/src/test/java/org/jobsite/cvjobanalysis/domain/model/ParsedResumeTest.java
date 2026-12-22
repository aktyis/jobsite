package org.jobsite.cvjobanalysis.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.event.ParserFeedbackRecorded;
import org.jobsite.cvjobanalysis.domain.event.ResumeParseCompleted;
import org.jobsite.cvjobanalysis.domain.event.ResumeParseFailed;
import org.junit.jupiter.api.Test;

class ParsedResumeTest {

  private static final Instant NOW = Instant.parse("2026-12-22T09:00:00Z");

  private static ParsedResume request(String type) {
    return ParsedResume.request(
        new ParsedResumeId(UUID.randomUUID()),
        new ResumeId(UUID.randomUUID()),
        new JobSeekerId(UUID.randomUUID()),
        new DocumentId(UUID.randomUUID()),
        type,
        NOW);
  }

  private static ParsedResume extracting() {
    ParsedResume p = request("pdf");
    p.startExtraction(NOW);
    return p;
  }

  private static ExtractedFieldId add(ParsedResume p, int confidence) {
    ExtractedFieldId id = new ExtractedFieldId(UUID.randomUUID());
    Result<ExtractedFieldId> r =
        p.addField(id, FieldSection.SKILL, "Excel", null, new ConfidenceScore(confidence), 70);
    assertThat(r.isSuccess()).isTrue();
    return id;
  }

  private static ParsedResume parsed(int confidence) {
    ParsedResume p = extracting();
    add(p, confidence);
    p.complete(Language.EN, new TaxonomyVersion(3), NOW);
    p.pullDomainEvents();
    return p;
  }

  @Test
  void u04RequestedLocksFields() {
    ParsedResume p = request("pdf");
    Result<ExtractedFieldId> r =
        p.addField(
            new ExtractedFieldId(UUID.randomUUID()),
            FieldSection.SKILL,
            "x",
            null,
            new ConfidenceScore(1),
            70);
    assertThat(r.error().code()).isEqualTo("CV_JOB_ANALYSIS_FIELDS_LOCKED");
    assertThat(p.extractedFields()).isEmpty();
  }

  @Test
  void u05NeedsReviewBothSides() {
    ParsedResume p = extracting();
    add(p, 69);
    add(p, 70);
    List<ExtractedField> f = p.extractedFields();
    assertThat(f.get(0).needsReview()).isTrue();
    assertThat(f.get(1).needsReview()).isFalse();
    assertThat(f).allMatch(x -> x.reviewState() == ReviewState.SUGGESTED);
    assertThat(f.get(0).ordinal()).isZero();
    assertThat(f.get(1).ordinal()).isEqualTo(1);
  }

  @Test
  void u06CompleteRaisesCounts() {
    ParsedResume p = extracting();
    add(p, 50);
    add(p, 90);
    assertThat(p.complete(Language.AR, new TaxonomyVersion(3), NOW).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(ParseStatus.PARSED);
    assertThat(p.detectedLanguage()).isEqualTo(Language.AR);
    assertThat(p.taxonomyVersion()).isEqualTo(new TaxonomyVersion(3));
    assertThat(p.completedAt()).isEqualTo(NOW);
    List<DomainEvent> events = p.pullDomainEvents();
    assertThat(events).containsExactly(new ResumeParseCompleted(p.id(), 2, 1, NOW));
    assertThat(p.pullDomainEvents()).isEmpty();
  }

  @Test
  void u07NoFieldsFails() {
    ParsedResume p = extracting();
    assertThat(p.complete(Language.EN, new TaxonomyVersion(1), NOW).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(ParseStatus.FAILED);
    assertThat(p.failureReason()).isEqualTo(ParseFailureReason.NO_FIELDS_EXTRACTED);
    assertThat(p.pullDomainEvents())
        .containsExactly(
            new ResumeParseFailed(p.id(), ParseFailureReason.NO_FIELDS_EXTRACTED, NOW));
  }

  @Test
  void u08FailClearsFields() {
    ParsedResume p = extracting();
    add(p, 80);
    add(p, 80);
    add(p, 80);
    assertThat(p.fail(ParseFailureReason.PARSER_ERROR, NOW).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(ParseStatus.FAILED);
    assertThat(p.extractedFields()).isEmpty();
    assertThat(p.failureReason()).isEqualTo(ParseFailureReason.PARSER_ERROR);
  }

  @Test
  void u09FailNeedsReason() {
    ParsedResume p = extracting();
    assertThat(p.fail(null, NOW).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_FAILURE_REASON_REQUIRED");
    assertThat(p.status()).isEqualTo(ParseStatus.EXTRACTING);
  }

  @Test
  void u10TransitionsOnlyWhereAllowed() {
    ParsedResume requested = request("pdf");
    assertThat(requested.complete(Language.EN, new TaxonomyVersion(1), NOW).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_INVALID_TRANSITION");
    assertThat(requested.status()).isEqualTo(ParseStatus.REQUESTED);
    assertThat(requested.fail(ParseFailureReason.NO_TEXT, NOW).isSuccess()).isTrue();

    ParsedResume ex = extracting();
    assertThat(ex.startExtraction(NOW).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_INVALID_TRANSITION");
    assertThat(ex.status()).isEqualTo(ParseStatus.EXTRACTING);

    ParsedResume done = parsed(80);
    assertThat(done.startExtraction(NOW).isFailure()).isTrue();
    assertThat(done.complete(Language.EN, new TaxonomyVersion(1), NOW).isFailure()).isTrue();
    assertThat(done.fail(ParseFailureReason.PARSER_ERROR, NOW).isFailure()).isTrue();
    assertThat(done.status()).isEqualTo(ParseStatus.PARSED);

    ParsedResume failed = request("exe");
    assertThat(failed.startExtraction(NOW).isFailure()).isTrue();
    assertThat(failed.fail(ParseFailureReason.NO_TEXT, NOW).isFailure()).isTrue();
    assertThat(failed.complete(Language.EN, new TaxonomyVersion(1), NOW).isFailure()).isTrue();
  }

  @Test
  void u11ParsedLocksFields() {
    ParsedResume p = parsed(80);
    assertThat(
            p.addField(
                    new ExtractedFieldId(UUID.randomUUID()),
                    FieldSection.SKILL,
                    "x",
                    null,
                    new ConfidenceScore(1),
                    70)
                .error()
                .code())
        .isEqualTo("CV_JOB_ANALYSIS_FIELDS_LOCKED");
  }

  @Test
  void u12CorrectionKeepsOriginal() {
    ParsedResume p = parsed(55);
    ExtractedField f = p.extractedFields().get(0);
    Result<Void> r =
        p.recordDecision(
            f.id(), new ReviewDecision.Corrected("Microsoft Excel"), NOW.plusSeconds(5));
    assertThat(r.isSuccess()).isTrue();
    ExtractedField after = p.extractedFields().get(0);
    assertThat(after.reviewState()).isEqualTo(ReviewState.CORRECTED);
    assertThat(after.correction().correctedValue()).isEqualTo("Microsoft Excel");
    assertThat(after.decidedAt()).isEqualTo(NOW.plusSeconds(5));
    assertThat(after.rawValue()).isEqualTo("Excel");
    assertThat(after.confidence().value()).isEqualTo(55);
    assertThat(p.pullDomainEvents())
        .containsExactly(new ParserFeedbackRecorded(p.id(), f.id(), NOW.plusSeconds(5)));
  }

  @Test
  void u13SameCorrectionTwiceIsOneEvent() {
    ParsedResume p = parsed(55);
    ExtractedFieldId id = p.extractedFields().get(0).id();
    p.recordDecision(id, new ReviewDecision.Corrected("MS"), NOW);
    p.pullDomainEvents();
    assertThat(
            p.recordDecision(id, new ReviewDecision.Corrected("MS"), NOW.plusSeconds(9))
                .isSuccess())
        .isTrue();
    assertThat(p.pullDomainEvents()).isEmpty();
    assertThat(p.extractedFields().get(0).decidedAt()).isEqualTo(NOW);
    p.recordDecision(id, new ReviewDecision.Corrected("Other"), NOW);
    assertThat(p.pullDomainEvents()).hasSize(1);
  }

  @Test
  void acceptAndRejectClearCorrection() {
    ParsedResume p = parsed(55);
    ExtractedFieldId id = p.extractedFields().get(0).id();
    p.recordDecision(id, new ReviewDecision.Corrected("MS"), NOW);
    p.recordDecision(id, new ReviewDecision.Accepted(), NOW);
    assertThat(p.extractedFields().get(0).reviewState()).isEqualTo(ReviewState.ACCEPTED);
    assertThat(p.extractedFields().get(0).correction()).isNull();
    p.recordDecision(id, new ReviewDecision.Rejected(), NOW);
    assertThat(p.extractedFields().get(0).reviewState()).isEqualTo(ReviewState.REJECTED);
    assertThat(p.recordDecision(id, new ReviewDecision.Corrected(" "), NOW).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_INVALID_FIELD");
  }

  @Test
  void u14UnknownField() {
    ParsedResume p = parsed(80);
    assertThat(
            p.recordDecision(
                    new ExtractedFieldId(UUID.randomUUID()), new ReviewDecision.Accepted(), NOW)
                .error()
                .code())
        .isEqualTo("CV_JOB_ANALYSIS_FIELD_NOT_FOUND");
  }

  @Test
  void u15DecisionOnFailed() {
    ParsedResume p = request("exe");
    assertThat(
            p.recordDecision(
                    new ExtractedFieldId(UUID.randomUUID()), new ReviewDecision.Accepted(), NOW)
                .error()
                .code())
        .isEqualTo("CV_JOB_ANALYSIS_INVALID_TRANSITION");
  }

  @Test
  void u16FileTypes() {
    assertThat(request("pdf").status()).isEqualTo(ParseStatus.REQUESTED);
    assertThat(request("DOCX").status()).isEqualTo(ParseStatus.REQUESTED);
    assertThat(request(" txt ").status()).isEqualTo(ParseStatus.REQUESTED);
    ParsedResume bad = request("exe");
    assertThat(bad.status()).isEqualTo(ParseStatus.FAILED);
    assertThat(bad.failureReason()).isEqualTo(ParseFailureReason.UNSUPPORTED_FILE);
    assertThat(bad.fileType()).isNull();
    assertThat(request(null).status()).isEqualTo(ParseStatus.FAILED);
    assertThat(bad.pullDomainEvents()).hasSize(1);
  }

  @Test
  void u17InvalidFieldValues() {
    ParsedResume p = extracting();
    ExtractedFieldId id = new ExtractedFieldId(UUID.randomUUID());
    assertThat(
            p.addField(id, FieldSection.SKILL, " ", null, new ConfidenceScore(1), 70)
                .error()
                .code())
        .isEqualTo("CV_JOB_ANALYSIS_INVALID_FIELD");
    assertThat(
            p.addField(id, FieldSection.SKILL, null, null, new ConfidenceScore(1), 70).isFailure())
        .isTrue();
    assertThat(
            p.addField(id, FieldSection.SKILL, "x".repeat(2001), null, new ConfidenceScore(1), 70)
                .isFailure())
        .isTrue();
    assertThat(
            p.addField(id, FieldSection.SKILL, "x".repeat(2000), null, new ConfidenceScore(1), 70)
                .isSuccess())
        .isTrue();
  }

  @Test
  void normalizedValueIsKept() {
    ParsedResume p = extracting();
    p.addField(
        new ExtractedFieldId(UUID.randomUUID()),
        FieldSection.SKILL,
        "Excel",
        new NormalizedSkill(new SkillCode("S1")),
        new ConfidenceScore(90),
        70);
    assertThat(p.extractedFields().get(0).normalizedValue())
        .isEqualTo(new NormalizedSkill(new SkillCode("S1")));
  }
}
