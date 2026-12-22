package org.jobsite.activitytracking.acceptance.support;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.repository.ActivityRecordRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * In-memory {@link ActivityRecordRepository}. Models the database rules the application relies on:
 * insert-only rows with a unique {@code (sourceEventId, occurredAt)} (INV-BC10-05), the seeker
 * purge matching {@code actorId = S OR subjectSeekerId = S} (package §5.4), and oldest-first batch
 * deletes. Not transactional: a failed batch does not undo earlier ones, which is exactly what
 * T-BC10-A10 expects of the real store (one transaction per batch).
 */
public final class InMemoryActivityRecordRepository implements ActivityRecordRepository {

  private final List<ActivityRecord> rows = new ArrayList<>();
  private ActivityType failingType;
  private int failingCall;
  private int callsOfFailingType;

  @Override
  public synchronized boolean append(ActivityRecord record) {
    boolean duplicate =
        rows.stream()
            .anyMatch(r ->
                r.sourceEventId().equals(record.sourceEventId())
                    && r.occurredAt().equals(record.occurredAt()));
    if (duplicate) {
      return false;
    }
    rows.add(record);
    return true;
  }

  @Override
  public synchronized Optional<ActivityActorType> findActorTypeOfActivation(UUID userAccountId) {
    return rows.stream()
        .filter(r -> r.activityType() == ActivityType.USER_ACCOUNT_ACTIVATED)
        .filter(r -> userAccountId.equals(r.actorId()))
        .max(Comparator.comparing(ActivityRecord::occurredAt))
        .map(ActivityRecord::actorType);
  }

  @Override
  public synchronized int deleteNonBusinessForSeeker(JobSeekerId seeker) {
    int before = rows.size();
    rows.removeIf(r -> !r.activityType().business() && involves(r, seeker));
    return before - rows.size();
  }

  @Override
  public synchronized int anonymizeBusinessForSeeker(JobSeekerId seeker) {
    int n = 0;
    for (int i = 0; i < rows.size(); i++) {
      ActivityRecord r = rows.get(i);
      if (r.activityType().business() && involves(r, seeker)) {
        rows.set(i, r.anonymize());
        n++;
      }
    }
    return n;
  }

  @Override
  public synchronized int deleteExpiredBatch(ActivityType type, Instant cutoff, int limit) {
    if (type == failingType && ++callsOfFailingType == failingCall) {
      throw new IllegalStateException("it: simulated database error");
    }
    List<ActivityRecord> batch =
        rows.stream()
            .filter(r -> r.activityType() == type && r.occurredAt().isBefore(cutoff))
            .sorted(Comparator.comparing(ActivityRecord::occurredAt))
            .limit(limit)
            .toList();
    for (ActivityRecord r : batch) {
      for (Iterator<ActivityRecord> it = rows.iterator(); it.hasNext(); ) {
        if (it.next().equals(r)) {
          it.remove();
          break;
        }
      }
    }
    return batch.size();
  }

  private static boolean involves(ActivityRecord r, JobSeekerId seeker) {
    return seeker.value().equals(r.actorId()) || seeker.value().equals(r.subjectSeekerId());
  }

  // ------------------------------------------------------------------ test access

  /** Makes the {@code n}-th call of {@code deleteExpiredBatch} for {@code type} throw. */
  public synchronized void failDeleteExpired(ActivityType type, int n) {
    failingType = type;
    failingCall = n;
    callsOfFailingType = 0;
  }

  /** Stops simulating the database error. */
  public synchronized void healDeleteExpired() {
    failingType = null;
  }

  public synchronized List<ActivityRecord> all() {
    return List.copyOf(rows);
  }

  public synchronized List<ActivityRecord> ofType(ActivityType type) {
    return rows.stream().filter(r -> r.activityType() == type).toList();
  }

  public synchronized int size() {
    return rows.size();
  }
}
