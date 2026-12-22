package org.jobsite.matching.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Behavior signals of one consenting seeker, per job (FR-87). Immutable. */
public record BehaviorProfile(JobSeekerId jobSeekerId, Map<JobPostingId, BehaviorWeight> signals) {

  public BehaviorProfile {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    signals = signals == null ? Map.of() : Map.copyOf(signals);
  }

  public static BehaviorProfile empty(JobSeekerId seeker) {
    return new BehaviorProfile(seeker, Map.of());
  }

  /** The weight as stored: scale 3, half-up (XR-40). */
  public static BigDecimal toStoredWeight(double weight) {
    return BigDecimal.valueOf(weight).setScale(BehaviorWeight.SCALE, RoundingMode.HALF_UP);
  }

  /** A copy with one more signal on {@code job}. */
  public BehaviorProfile withSignal(JobPostingId job, BigDecimal weight, Instant at) {
    Map<JobPostingId, BehaviorWeight> copy = new HashMap<>(signals);
    BehaviorWeight existing = copy.get(job);
    copy.put(job, existing == null ? new BehaviorWeight(weight, 1, at) : existing.plus(weight, at));
    return new BehaviorProfile(jobSeekerId, copy);
  }
}
