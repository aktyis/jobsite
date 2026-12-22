package org.jobsite.matching.domain.policy;

import org.jobsite.matching.domain.model.CriterionStatus;

/** What the job does not ask for is not applicable; what the seeker did not tell is unknown. */
public final class NoInferencePolicy {

  private NoInferencePolicy() {}

  public static CriterionStatus statusFor(boolean jobRequires, boolean seekerHasData) {
    if (!jobRequires) {
      return CriterionStatus.NOT_APPLICABLE;
    }
    if (!seekerHasData) {
      return CriterionStatus.UNKNOWN;
    }
    return CriterionStatus.SCORED;
  }
}
