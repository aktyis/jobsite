package org.jobsite.cvjobanalysis.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Entity;

/**
 * One piece of information found in a CV. The raw value and the confidence never change
 * (INV-BC09-04); only the review state and the correction do, and only through {@link
 * ParsedResume}.
 */
public final class ExtractedField extends Entity<ExtractedFieldId> {

  public static final int MAX_VALUE_LENGTH = 2000;

  private final int ordinal;
  private final FieldSection section;
  private final String rawValue;
  private final NormalizedValue normalizedValue;
  private final ConfidenceScore confidence;
  private final boolean needsReview;
  private ReviewState reviewState;
  private FieldCorrection correction;
  private Instant decidedAt;

  private ExtractedField(
      ExtractedFieldId id,
      int ordinal,
      FieldSection section,
      String rawValue,
      NormalizedValue normalizedValue,
      ConfidenceScore confidence,
      boolean needsReview,
      ReviewState reviewState,
      FieldCorrection correction,
      Instant decidedAt) {
    super(id);
    this.ordinal = ordinal;
    this.section = Objects.requireNonNull(section, "section");
    this.rawValue = Objects.requireNonNull(rawValue, "rawValue");
    this.normalizedValue = normalizedValue;
    this.confidence = Objects.requireNonNull(confidence, "confidence");
    this.needsReview = needsReview;
    this.reviewState = Objects.requireNonNull(reviewState, "reviewState");
    this.correction = correction;
    this.decidedAt = decidedAt;
  }

  static ExtractedField suggested(
      ExtractedFieldId id,
      int ordinal,
      FieldSection section,
      String rawValue,
      NormalizedValue normalizedValue,
      ConfidenceScore confidence,
      boolean needsReview) {
    return new ExtractedField(
        id,
        ordinal,
        section,
        rawValue,
        normalizedValue,
        confidence,
        needsReview,
        ReviewState.SUGGESTED,
        null,
        null);
  }

  /** Rebuilds a stored field. */
  public static ExtractedField restore(
      ExtractedFieldId id,
      int ordinal,
      FieldSection section,
      String rawValue,
      NormalizedValue normalizedValue,
      ConfidenceScore confidence,
      boolean needsReview,
      ReviewState reviewState,
      FieldCorrection correction,
      Instant decidedAt) {
    return new ExtractedField(
        id,
        ordinal,
        section,
        rawValue,
        normalizedValue,
        confidence,
        needsReview,
        reviewState,
        correction,
        decidedAt);
  }

  void accept(Instant now) {
    reviewState = ReviewState.ACCEPTED;
    correction = null;
    decidedAt = now;
  }

  void reject(Instant now) {
    reviewState = ReviewState.REJECTED;
    correction = null;
    decidedAt = now;
  }

  void correct(String value, Instant now) {
    reviewState = ReviewState.CORRECTED;
    correction = new FieldCorrection(value, now);
    decidedAt = now;
  }

  public int ordinal() {
    return ordinal;
  }

  public FieldSection section() {
    return section;
  }

  public String rawValue() {
    return rawValue;
  }

  /** The normalized value, null when the field is not normalized. */
  public NormalizedValue normalizedValue() {
    return normalizedValue;
  }

  public ConfidenceScore confidence() {
    return confidence;
  }

  public boolean needsReview() {
    return needsReview;
  }

  public ReviewState reviewState() {
    return reviewState;
  }

  /** The correction, null unless the state is CORRECTED. */
  public FieldCorrection correction() {
    return correction;
  }

  /** When the seeker decided, null while the field is only suggested. */
  public Instant decidedAt() {
    return decidedAt;
  }
}
