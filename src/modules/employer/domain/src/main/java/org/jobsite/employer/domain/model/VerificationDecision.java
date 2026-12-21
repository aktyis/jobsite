package org.jobsite.employer.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** One officer decision on a verification request, with officer, reason and time. */
public record VerificationDecision(
    UserAccountId officerId, DecisionType decision, String reason, Instant at)
    implements ValueObject {

  public VerificationDecision {
    Objects.requireNonNull(officerId, "officerId");
    Objects.requireNonNull(decision, "decision");
    Objects.requireNonNull(at, "at");
  }
}
