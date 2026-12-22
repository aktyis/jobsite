package org.jobsite.cvjobanalysis.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.event.ParserFeedbackRecorded;
import org.jobsite.cvjobanalysis.domain.event.ResumeParseCompleted;
import org.jobsite.cvjobanalysis.domain.event.ResumeParseFailed;

/**
 * One parse attempt of one CV file (package §5.1). State machine: REQUESTED, EXTRACTING, PARSED or
 * FAILED; fields are added only while EXTRACTING, a PARSED result changes only through review
 * decisions.
 */
public final class ParsedResume extends AggregateRoot<ParsedResumeId> {

  private final ResumeId resumeId;
  private final JobSeekerId jobSeekerId;
  private final DocumentId documentId;
  private final ResumeFileType fileType;
  private final Instant requestedAt;
  private final List<ExtractedField> fields;
  private ParseStatus status;
  private Language detectedLanguage;
  private TaxonomyVersion taxonomyVersion;
  private ParseFailureReason failureReason;
  private Instant completedAt;

  private ParsedResume(
      ParsedResumeId id,
      ResumeId resumeId,
      JobSeekerId jobSeekerId,
      DocumentId documentId,
      ResumeFileType fileType,
      ParseStatus status,
      Language detectedLanguage,
      TaxonomyVersion taxonomyVersion,
      ParseFailureReason failureReason,
      Instant requestedAt,
      Instant completedAt,
      long version,
      List<ExtractedField> fields) {
    super(id, version);
    this.resumeId = Objects.requireNonNull(resumeId, "resumeId");
    this.jobSeekerId = Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    this.documentId = Objects.requireNonNull(documentId, "documentId");
    this.fileType = fileType;
    this.status = Objects.requireNonNull(status, "status");
    this.detectedLanguage = detectedLanguage;
    this.taxonomyVersion = taxonomyVersion;
    this.failureReason = failureReason;
    this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt");
    this.completedAt = completedAt;
    this.fields = new ArrayList<>(fields);
  }

  /** A new parse: REQUESTED, or FAILED(UNSUPPORTED_FILE) at once for an unknown file type. */
  public static ParsedResume request(
      ParsedResumeId id,
      ResumeId resumeId,
      JobSeekerId jobSeekerId,
      DocumentId documentId,
      String fileType,
      Instant now) {
    ResumeFileType type = parseFileType(fileType);
    ParsedResume p =
        new ParsedResume(
            id,
            resumeId,
            jobSeekerId,
            documentId,
            type,
            ParseStatus.REQUESTED,
            null,
            null,
            null,
            now,
            null,
            0L,
            List.of());
    if (type == null) {
      p.failNow(ParseFailureReason.UNSUPPORTED_FILE, now);
    }
    return p;
  }

  /** Rebuilds a stored parse. */
  public static ParsedResume restore(
      ParsedResumeId id,
      ResumeId resumeId,
      JobSeekerId jobSeekerId,
      DocumentId documentId,
      ResumeFileType fileType,
      ParseStatus status,
      Language detectedLanguage,
      TaxonomyVersion taxonomyVersion,
      ParseFailureReason failureReason,
      Instant requestedAt,
      Instant completedAt,
      long version,
      List<ExtractedField> fields) {
    return new ParsedResume(
        id,
        resumeId,
        jobSeekerId,
        documentId,
        fileType,
        status,
        detectedLanguage,
        taxonomyVersion,
        failureReason,
        requestedAt,
        completedAt,
        version,
        fields);
  }

  private static ResumeFileType parseFileType(String fileType) {
    if (fileType == null) {
      return null;
    }
    try {
      return ResumeFileType.valueOf(fileType.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  /** REQUESTED to EXTRACTING. */
  public Result<Void> startExtraction(Instant now) {
    Objects.requireNonNull(now, "now");
    if (status != ParseStatus.REQUESTED) {
      return Result.failure(CvJobAnalysisErrors.invalidTransition(status + " -> EXTRACTING"));
    }
    status = ParseStatus.EXTRACTING;
    return Result.success();
  }

  /**
   * Adds a field while EXTRACTING; it needs review when its confidence is below the threshold
   * (INV-BC09-02).
   */
  public Result<ExtractedFieldId> addField(
      ExtractedFieldId id,
      FieldSection section,
      String rawValue,
      NormalizedValue normalizedValue,
      ConfidenceScore confidence,
      int lowConfidenceThreshold) {
    if (status != ParseStatus.EXTRACTING) {
      return Result.failure(CvJobAnalysisErrors.fieldsLocked());
    }
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(section, "section");
    Objects.requireNonNull(confidence, "confidence");
    if (rawValue == null || rawValue.isBlank()) {
      return Result.failure(CvJobAnalysisErrors.invalidField("the value is blank"));
    }
    if (rawValue.length() > ExtractedField.MAX_VALUE_LENGTH) {
      return Result.failure(CvJobAnalysisErrors.invalidField("the value is too long"));
    }
    fields.add(
        ExtractedField.suggested(
            id,
            fields.size(),
            section,
            rawValue,
            normalizedValue,
            confidence,
            confidence.isBelow(lowConfidenceThreshold)));
    return Result.success(id);
  }

  /** EXTRACTING to PARSED, or to FAILED(NO_FIELDS_EXTRACTED) without a field. */
  public Result<Void> complete(Language detected, TaxonomyVersion version, Instant now) {
    Objects.requireNonNull(now, "now");
    if (status != ParseStatus.EXTRACTING) {
      return Result.failure(CvJobAnalysisErrors.invalidTransition(status + " -> PARSED"));
    }
    if (fields.isEmpty()) {
      failNow(ParseFailureReason.NO_FIELDS_EXTRACTED, now);
      return Result.success();
    }
    status = ParseStatus.PARSED;
    detectedLanguage = Objects.requireNonNull(detected, "detected");
    taxonomyVersion = Objects.requireNonNull(version, "version");
    completedAt = now;
    raise(new ResumeParseCompleted(id(), fields.size(), needsReviewCount(), now));
    return Result.success();
  }

  /** REQUESTED or EXTRACTING to FAILED; clears the fields. */
  public Result<Void> fail(ParseFailureReason reason, Instant now) {
    Objects.requireNonNull(now, "now");
    if (reason == null) {
      return Result.failure(CvJobAnalysisErrors.failureReasonRequired());
    }
    if (status != ParseStatus.REQUESTED && status != ParseStatus.EXTRACTING) {
      return Result.failure(CvJobAnalysisErrors.invalidTransition(status + " -> FAILED"));
    }
    failNow(reason, now);
    return Result.success();
  }

  private void failNow(ParseFailureReason reason, Instant now) {
    status = ParseStatus.FAILED;
    failureReason = reason;
    completedAt = now;
    fields.clear();
    raise(new ResumeParseFailed(id(), reason, now));
  }

  /**
   * Records the seeker's decision on one field of a PARSED result. The same decision again is a
   * no-op; the original value and confidence are never touched (INV-BC09-04).
   */
  public Result<Void> recordDecision(
      ExtractedFieldId fieldId, ReviewDecision decision, Instant now) {
    Objects.requireNonNull(decision, "decision");
    Objects.requireNonNull(now, "now");
    if (status != ParseStatus.PARSED) {
      return Result.failure(CvJobAnalysisErrors.invalidTransition(status + " -> decision"));
    }
    ExtractedField field =
        fields.stream().filter(f -> f.id().equals(fieldId)).findFirst().orElse(null);
    if (field == null) {
      return Result.failure(CvJobAnalysisErrors.fieldNotFound());
    }
    switch (decision) {
      case ReviewDecision.Accepted a -> {
        if (field.reviewState() != ReviewState.ACCEPTED) {
          field.accept(now);
        }
      }
      case ReviewDecision.Rejected r -> {
        if (field.reviewState() != ReviewState.REJECTED) {
          field.reject(now);
        }
      }
      case ReviewDecision.Corrected c -> {
        String value = c.value();
        if (value.isBlank() || value.length() > ExtractedField.MAX_VALUE_LENGTH) {
          return Result.failure(CvJobAnalysisErrors.invalidField("the corrected value"));
        }
        boolean same =
            field.reviewState() == ReviewState.CORRECTED
                && field.correction().correctedValue().equals(value);
        if (!same) {
          field.correct(value, now);
          raise(new ParserFeedbackRecorded(id(), fieldId, now));
        }
      }
    }
    return Result.success();
  }

  public ResumeId resumeId() {
    return resumeId;
  }

  public JobSeekerId jobSeekerId() {
    return jobSeekerId;
  }

  public DocumentId documentId() {
    return documentId;
  }

  /** The file type, null when #3 named an unknown one. */
  public ResumeFileType fileType() {
    return fileType;
  }

  public ParseStatus status() {
    return status;
  }

  /** The dominant language, null until PARSED. */
  public Language detectedLanguage() {
    return detectedLanguage;
  }

  /** The taxonomy version used, null until PARSED. */
  public TaxonomyVersion taxonomyVersion() {
    return taxonomyVersion;
  }

  /** The failure reason, null unless FAILED. */
  public ParseFailureReason failureReason() {
    return failureReason;
  }

  public Instant requestedAt() {
    return requestedAt;
  }

  public Instant completedAt() {
    return completedAt;
  }

  public List<ExtractedField> extractedFields() {
    return List.copyOf(fields);
  }

  public int fieldCount() {
    return fields.size();
  }

  public int needsReviewCount() {
    return (int) fields.stream().filter(ExtractedField::needsReview).count();
  }
}
