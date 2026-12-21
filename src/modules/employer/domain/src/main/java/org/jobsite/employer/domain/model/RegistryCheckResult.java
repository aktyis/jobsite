package org.jobsite.employer.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** The three registry checks of one automatic verification (package §5.2). */
public record RegistryCheckResult(
    CheckOutcome registrationNumber, CheckOutcome vatNumber, CheckOutcome mobile, Instant checkedAt)
    implements ValueObject {

  public RegistryCheckResult {
    Objects.requireNonNull(registrationNumber, "registrationNumber");
    Objects.requireNonNull(vatNumber, "vatNumber");
    Objects.requireNonNull(mobile, "mobile");
    Objects.requireNonNull(checkedAt, "checkedAt");
  }

  /** INV-08: automatic verification needs all three MATCH. */
  public boolean allMatch() {
    return registrationNumber == CheckOutcome.MATCH
        && vatNumber == CheckOutcome.MATCH
        && mobile == CheckOutcome.MATCH;
  }

  /**
   * The #21b reason (package §7 {@code VerificationFailureReason}): {@code CHECK_MISMATCH:<failed
   * checks>} if any check mismatched, else {@code REGISTRY_UNAVAILABLE}.
   */
  public String failureReason() {
    List<String> mismatched = new ArrayList<>();
    if (registrationNumber == CheckOutcome.MISMATCH) {
      mismatched.add("registrationNumber");
    }
    if (vatNumber == CheckOutcome.MISMATCH) {
      mismatched.add("vatNumber");
    }
    if (mobile == CheckOutcome.MISMATCH) {
      mismatched.add("mobile");
    }
    return mismatched.isEmpty()
        ? "REGISTRY_UNAVAILABLE"
        : "CHECK_MISMATCH:" + String.join(",", mismatched);
  }
}
