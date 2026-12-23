package org.jobsite.activitytracking.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** The seeker's behavior-tracking consent as mirrored from BC-04 (package §5.3). */
public record SeekerConsent(
    JobSeekerId jobSeekerId, boolean consentGiven, Instant changedAt, UUID sourceEventId) {

  public SeekerConsent {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(changedAt, "changedAt");
    Objects.requireNonNull(sourceEventId, "sourceEventId");
  }

  /**
   * INV-BC10-09: the incoming change replaces the current one only if it is strictly newer; equal
   * or older is ignored (empty).
   */
  public static Optional<SeekerConsent> accept(
      Optional<SeekerConsent> current, SeekerConsent incoming) {
    boolean newer = current.map(c -> incoming.changedAt().isAfter(c.changedAt())).orElse(true);
    return newer ? Optional.of(incoming) : Optional.empty();
  }
}
