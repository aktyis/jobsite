package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** A job recommended to a seeker; the state only moves forward (package 5.6, INV-BC11-26). */
public final class Recommendation extends AggregateRoot<RecommendationId> {

  private final JobSeekerId jobSeekerId;
  private final JobPostingId jobPostingId;
  private final RecommendationReason reason;
  private final RecommendationChannel channel;
  private RecommendationState state;
  private final int matchScoreAtIssue;
  private final LocalDate batchWeek;
  private final Instant issuedAt;
  private Instant stateChangedAt;

  private Recommendation(
      RecommendationId id,
      JobSeekerId jobSeekerId,
      JobPostingId jobPostingId,
      RecommendationReason reason,
      RecommendationChannel channel,
      RecommendationState state,
      int matchScoreAtIssue,
      LocalDate batchWeek,
      Instant issuedAt,
      Instant stateChangedAt,
      long version) {
    super(id, version);
    this.jobSeekerId = Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    this.jobPostingId = Objects.requireNonNull(jobPostingId, "jobPostingId");
    this.reason = Objects.requireNonNull(reason, "reason");
    this.channel = Objects.requireNonNull(channel, "channel");
    this.state = Objects.requireNonNull(state, "state");
    if (matchScoreAtIssue < 0 || matchScoreAtIssue > 100) {
      throw new IllegalArgumentException("matchScoreAtIssue must be 0..100");
    }
    this.matchScoreAtIssue = matchScoreAtIssue;
    if ((channel == RecommendationChannel.WEEKLY_DIGEST) != (batchWeek != null)) {
      throw new IllegalArgumentException("batchWeek is set exactly for WEEKLY_DIGEST");
    }
    this.batchWeek = batchWeek;
    this.issuedAt = Objects.requireNonNull(issuedAt, "issuedAt");
    this.stateChangedAt = Objects.requireNonNull(stateChangedAt, "stateChangedAt");
  }

  /** A new ISSUED recommendation; {@code batchWeek} is the Monday for WEEKLY_DIGEST, else null. */
  public static Recommendation issue(
      RecommendationId id,
      JobSeekerId seeker,
      JobPostingId job,
      RecommendationReason reason,
      RecommendationChannel channel,
      int matchScore,
      LocalDate batchWeek,
      Instant now) {
    return new Recommendation(
        id,
        seeker,
        job,
        reason,
        channel,
        RecommendationState.ISSUED,
        matchScore,
        batchWeek,
        now,
        now,
        0L);
  }

  public static Recommendation restore(
      RecommendationId id,
      JobSeekerId seeker,
      JobPostingId job,
      RecommendationReason reason,
      RecommendationChannel channel,
      RecommendationState state,
      int matchScore,
      LocalDate batchWeek,
      Instant issuedAt,
      Instant stateChangedAt,
      long version) {
    return new Recommendation(
        id,
        seeker,
        job,
        reason,
        channel,
        state,
        matchScore,
        batchWeek,
        issuedAt,
        stateChangedAt,
        version);
  }

  /** ISSUED to VIEWED; repeating VIEWED is a no-op. True if the state changed. */
  public Result<Boolean> markViewed(Instant now) {
    return switch (state) {
      case ISSUED -> moveTo(RecommendationState.VIEWED, now);
      case VIEWED -> Result.success(false);
      case APPLIED, DISMISSED -> Result.failure(MatchingErrors.invalidTransition());
    };
  }

  /** ISSUED or VIEWED to APPLIED; repeating APPLIED is a no-op. */
  public Result<Boolean> markApplied(Instant now) {
    return switch (state) {
      case ISSUED, VIEWED -> moveTo(RecommendationState.APPLIED, now);
      case APPLIED -> Result.success(false);
      case DISMISSED -> Result.failure(MatchingErrors.invalidTransition());
    };
  }

  /** ISSUED or VIEWED to DISMISSED; repeating DISMISSED is a no-op. */
  public Result<Boolean> dismiss(Instant now) {
    return switch (state) {
      case ISSUED, VIEWED -> moveTo(RecommendationState.DISMISSED, now);
      case DISMISSED -> Result.success(false);
      case APPLIED -> Result.failure(MatchingErrors.invalidTransition());
    };
  }

  private Result<Boolean> moveTo(RecommendationState next, Instant now) {
    this.state = next;
    this.stateChangedAt = now;
    return Result.success(true);
  }

  /** ISSUED or VIEWED. */
  public boolean isOpen() {
    return state == RecommendationState.ISSUED || state == RecommendationState.VIEWED;
  }

  public JobSeekerId jobSeekerId() {
    return jobSeekerId;
  }

  public JobPostingId jobPostingId() {
    return jobPostingId;
  }

  public RecommendationReason reason() {
    return reason;
  }

  public RecommendationChannel channel() {
    return channel;
  }

  public RecommendationState state() {
    return state;
  }

  public int matchScoreAtIssue() {
    return matchScoreAtIssue;
  }

  public LocalDate batchWeek() {
    return batchWeek;
  }

  public Instant issuedAt() {
    return issuedAt;
  }

  public Instant stateChangedAt() {
    return stateChangedAt;
  }
}
