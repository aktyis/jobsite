package org.jobsite.activitytracking.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.SeekerConsent;
import org.jobsite.activitytracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.activitytracking.domain.repository.SeekerConsentRepository;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** {@code RecordConsent} (#47): mirrors the seeker's consent, newest change wins (INV-BC10-09). */
public final class RecordConsentService {

  private final SeekerConsentRepository consents;
  private final PurgedSeekerRepository purgedSeekers;

  public RecordConsentService(
      SeekerConsentRepository consents, PurgedSeekerRepository purgedSeekers) {
    this.consents = Objects.requireNonNull(consents, "consents");
    this.purgedSeekers = Objects.requireNonNull(purgedSeekers, "purgedSeekers");
  }

  /** Applies the change if newer; ignored for a purged seeker (Q-BC10-P08). */
  public Result<Void> record(
      JobSeekerId seeker, boolean consentGiven, Instant changedAt, UUID sourceEventId) {
    purgedSeekers.lockSeeker(seeker);
    if (purgedSeekers.exists(seeker)) {
      return Result.success();
    }
    SeekerConsent.accept(
            consents.find(seeker),
            new SeekerConsent(seeker, consentGiven, changedAt, sourceEventId))
        .ifPresent(consents::save);
    return Result.success();
  }
}
