package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.matching.domain.event.MatchCrossedThreshold;

/** The match of one seeker and one job (package 5.2). Withdrawn matches keep their score. */
public final class Match extends AggregateRoot<MatchId> {

  private final EmployerId employerId;
  private MatchScore score;
  private FitInsight fitInsight;
  private ComputationStamp computedWith;
  private MatchState state;
  private Instant computedAt;

  private Match(
      MatchId id,
      EmployerId employerId,
      MatchScore score,
      FitInsight fitInsight,
      ComputationStamp computedWith,
      MatchState state,
      Instant computedAt,
      long version) {
    super(id, version);
    this.employerId = employerId;
    this.score = Objects.requireNonNull(score, "score");
    this.fitInsight = Objects.requireNonNull(fitInsight, "fitInsight");
    this.computedWith = Objects.requireNonNull(computedWith, "computedWith");
    this.state = Objects.requireNonNull(state, "state");
    this.computedAt = Objects.requireNonNull(computedAt, "computedAt");
  }

  /** A new match; a score at or above the threshold raises {@link MatchCrossedThreshold}. */
  public static Match compute(
      MatchId id, EmployerId employerId, ScoringResult r, MatchThreshold t, Instant now) {
    MatchState state = t.stateFor(r.score().overall());
    Match match = new Match(id, employerId, r.score(), r.insight(), r.stamp(), state, now, 0L);
    if (NotificationWorthinessPolicy.shouldPublish(null, state)) {
      match.raise(new MatchCrossedThreshold(id, r.score().overall(), now));
    }
    return match;
  }

  /** Rebuilds the aggregate from storage. */
  public static Match restore(
      MatchId id,
      EmployerId employerId,
      MatchScore score,
      FitInsight fitInsight,
      ComputationStamp computedWith,
      MatchState state,
      Instant computedAt,
      long version) {
    return new Match(id, employerId, score, fitInsight, computedWith, state, computedAt, version);
  }

  /**
   * Replaces the score unless the stamp is unchanged and the match is not withdrawn (INV-BC11-12).
   * Raises {@link MatchCrossedThreshold} only for a crossing into ABOVE_THRESHOLD (INV-BC11-22).
   *
   * @return true if anything changed
   */
  public boolean recalculate(ScoringResult r, MatchThreshold t, Instant now) {
    if (state != MatchState.WITHDRAWN && r.stamp().equals(computedWith)) {
      return false;
    }
    MatchState before = state;
    this.score = r.score();
    this.fitInsight = r.insight();
    this.computedWith = r.stamp();
    this.state = t.stateFor(r.score().overall());
    this.computedAt = now;
    if (NotificationWorthinessPolicy.shouldPublish(before, state)) {
      raise(new MatchCrossedThreshold(id(), r.score().overall(), now));
    }
    return true;
  }

  /** Withdraws the match, keeping score and stamp for audit (no event). False if already so. */
  public boolean withdraw() {
    if (state == MatchState.WITHDRAWN) {
      return false;
    }
    this.state = MatchState.WITHDRAWN;
    return true;
  }

  public EmployerId employerId() {
    return employerId;
  }

  public MatchScore score() {
    return score;
  }

  public FitInsight fitInsight() {
    return fitInsight;
  }

  public ComputationStamp computedWith() {
    return computedWith;
  }

  public MatchState state() {
    return state;
  }

  public Instant computedAt() {
    return computedAt;
  }
}
