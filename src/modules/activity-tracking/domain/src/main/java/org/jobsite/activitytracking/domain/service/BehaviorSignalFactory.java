package org.jobsite.activitytracking.domain.service;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.BehaviorSignal;
import org.jobsite.activitytracking.domain.model.SignalCandidate;
import org.jobsite.activitytracking.domain.policy.SignalWeightingPolicy;

/** Builds a {@link BehaviorSignal} from a candidate, weighted by the policy. */
public final class BehaviorSignalFactory {

  public BehaviorSignal create(
      SignalCandidate candidate,
      SignalWeightingPolicy policy,
      Instant occurredAt,
      UUID sourceEventId) {
    return new BehaviorSignal(
        candidate.seeker(),
        candidate.type(),
        candidate.jobPostingId(),
        policy.weightOf(candidate.type()),
        occurredAt,
        sourceEventId);
  }
}
