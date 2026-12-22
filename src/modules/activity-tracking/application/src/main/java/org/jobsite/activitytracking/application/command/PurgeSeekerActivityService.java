package org.jobsite.activitytracking.application.command;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.activitytracking.domain.model.PurgedSeeker;
import org.jobsite.activitytracking.domain.repository.ActivityRecordRepository;
import org.jobsite.activitytracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.activitytracking.domain.repository.SeekerConsentRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * {@code PurgeSeekerActivity} (INV-BC10-03): deletes the seeker's non-business records, anonymises
 * business records, deletes the consent and writes the tombstone, in the caller's one transaction
 * (the named exception to one transaction = one aggregate, slice plan rule 6). Idempotent.
 */
public final class PurgeSeekerActivityService {

  private final ActivityRecordRepository records;
  private final SeekerConsentRepository consents;
  private final PurgedSeekerRepository purgedSeekers;
  private final QueuedSignalPurger queuedSignals;

  public PurgeSeekerActivityService(
      ActivityRecordRepository records,
      SeekerConsentRepository consents,
      PurgedSeekerRepository purgedSeekers,
      QueuedSignalPurger queuedSignals) {
    this.records = Objects.requireNonNull(records, "records");
    this.consents = Objects.requireNonNull(consents, "consents");
    this.purgedSeekers = Objects.requireNonNull(purgedSeekers, "purgedSeekers");
    this.queuedSignals = Objects.requireNonNull(queuedSignals, "queuedSignals");
  }

  public SeekerPurgeResult purge(JobSeekerId seeker, Instant purgedAt) {
    purgedSeekers.lockSeeker(seeker);
    int deleted = records.deleteNonBusinessForSeeker(seeker);
    int anonymized = records.anonymizeBusinessForSeeker(seeker);
    queuedSignals.deleteQueuedSignalsOf(seeker);
    consents.delete(seeker);
    purgedSeekers.upsert(new PurgedSeeker(seeker, purgedAt));
    return new SeekerPurgeResult(deleted, anonymized, purgedAt);
  }
}
