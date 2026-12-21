package org.jobsite.jobseekerprofile.domain.model.deletion;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * The AccountDeletion process state (Saga Catalog §2, INV-BC04-13). One row per seeker; starting
 * again never resets it.
 */
public final class AccountDeletion extends AggregateRoot<JobSeekerId> {

  private AccountDeletionState state;
  private final Instant requestedAt;
  private final Instant deadlineAt;
  private final UUID originEventId;
  private final UUID originCorrelationId;
  private final Map<DeletionContext, PurgeAck> acks = new EnumMap<>(DeletionContext.class);
  private int retryCount;
  private Instant lastRetryAt;
  private Instant escalatedAt;
  private Instant completedAt;

  private AccountDeletion(
      JobSeekerId jobSeekerId,
      long version,
      AccountDeletionState state,
      Instant requestedAt,
      Instant deadlineAt,
      UUID originEventId,
      UUID originCorrelationId,
      Collection<PurgeAck> acks,
      int retryCount,
      Instant lastRetryAt,
      Instant escalatedAt,
      Instant completedAt) {
    super(jobSeekerId, version);
    this.state = Objects.requireNonNull(state, "state");
    this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt");
    this.deadlineAt = Objects.requireNonNull(deadlineAt, "deadlineAt");
    this.originEventId = Objects.requireNonNull(originEventId, "originEventId");
    this.originCorrelationId = Objects.requireNonNull(originCorrelationId, "originCorrelationId");
    acks.forEach(a -> this.acks.put(a.context(), a));
    this.retryCount = retryCount;
    this.lastRetryAt = lastRetryAt;
    this.escalatedAt = escalatedAt;
    this.completedAt = completedAt;
  }

  /** Starts the process from the own #8 (SAGA-AD-1): STARTED, deadline = requestedAt + timeout. */
  public static AccountDeletion start(
      JobSeekerId jobSeekerId,
      Instant requestedAt,
      AccountDeletionTimeoutPolicy policy,
      UUID originEventId,
      UUID originCorrelationId) {
    return new AccountDeletion(
        jobSeekerId,
        0L,
        AccountDeletionState.STARTED,
        requestedAt,
        requestedAt.plus(policy.ackTimeout()),
        originEventId,
        originCorrelationId,
        List.of(),
        0,
        null,
        null,
        null);
  }

  /** Rehydrates a stored process. */
  public static AccountDeletion restore(
      JobSeekerId jobSeekerId,
      long version,
      AccountDeletionState state,
      Instant requestedAt,
      Instant deadlineAt,
      UUID originEventId,
      UUID originCorrelationId,
      Collection<PurgeAck> acks,
      int retryCount,
      Instant lastRetryAt,
      Instant escalatedAt,
      Instant completedAt) {
    return new AccountDeletion(
        jobSeekerId,
        version,
        state,
        requestedAt,
        deadlineAt,
        originEventId,
        originCorrelationId,
        acks,
        retryCount,
        lastRetryAt,
        escalatedAt,
        completedAt);
  }

  /**
   * Records one acknowledgment (SAGA-AD-2). A duplicate, or any ack once COMPLETED, changes
   * nothing. The last missing one completes the process at {@code now}.
   */
  public AckOutcome acknowledge(
      DeletionContext context, Instant purgedAt, UUID sourceEventId, Instant now) {
    Objects.requireNonNull(context, "context");
    if (state == AccountDeletionState.COMPLETED || acks.containsKey(context)) {
      return AckOutcome.IGNORED;
    }
    acks.put(context, new PurgeAck(context, purgedAt, sourceEventId, now));
    if (acks.size() == DeletionContext.values().length) {
      state = AccountDeletionState.COMPLETED;
      completedAt = now;
      return AckOutcome.COMPLETED;
    }
    if (state == AccountDeletionState.STARTED) {
      state = AccountDeletionState.IN_PROGRESS;
    }
    return AckOutcome.RECORDED;
  }

  /** STARTED/IN_PROGRESS past the deadline → STALLED. Returns whether it changed. */
  public boolean stallIfOverdue(Instant now) {
    if ((state == AccountDeletionState.STARTED || state == AccountDeletionState.IN_PROGRESS)
        && !now.isBefore(deadlineAt)) {
      state = AccountDeletionState.STALLED;
      return true;
    }
    return false;
  }

  /** STALLED and no re-publish yet or the last one at least {@code interval} ago. */
  public boolean retryDue(Instant now, AccountDeletionTimeoutPolicy policy) {
    return state == AccountDeletionState.STALLED
        && (lastRetryAt == null || !now.isBefore(lastRetryAt.plus(policy.retryInterval())));
  }

  /** Counts a re-publish of #8. */
  public void recordRetry(Instant now) {
    retryCount++;
    lastRetryAt = now;
  }

  /** Once, at requestedAt + escalateAfter, while not COMPLETED. Returns whether it escalated. */
  public boolean escalateIfDue(Instant now, AccountDeletionTimeoutPolicy policy) {
    if (state == AccountDeletionState.COMPLETED || escalatedAt != null) {
      return false;
    }
    if (now.isBefore(requestedAt.plus(policy.escalateAfter()))) {
      return false;
    }
    escalatedAt = now;
    return true;
  }

  /** requestedAt + the legal deadline (30 d). */
  public Instant legalDeadlineAt(AccountDeletionTimeoutPolicy policy) {
    return requestedAt.plus(policy.legalDeadline());
  }

  /** Acknowledged contexts in enum order. */
  public Set<DeletionContext> acknowledgedContexts() {
    return acks.isEmpty()
        ? EnumSet.noneOf(DeletionContext.class)
        : EnumSet.copyOf(acks.keySet());
  }

  /** Missing contexts in enum order. */
  public Set<DeletionContext> missingContexts() {
    return EnumSet.complementOf(
        acks.isEmpty() ? EnumSet.noneOf(DeletionContext.class) : EnumSet.copyOf(acks.keySet()));
  }

  public List<PurgeAck> acks() {
    return List.copyOf(new ArrayList<>(acks.values()));
  }

  public JobSeekerId jobSeekerId() {
    return id();
  }

  public AccountDeletionState state() {
    return state;
  }

  public Instant requestedAt() {
    return requestedAt;
  }

  public Instant deadlineAt() {
    return deadlineAt;
  }

  public UUID originEventId() {
    return originEventId;
  }

  public UUID originCorrelationId() {
    return originCorrelationId;
  }

  public int retryCount() {
    return retryCount;
  }

  public Instant lastRetryAt() {
    return lastRetryAt;
  }

  public Instant escalatedAt() {
    return escalatedAt;
  }

  public Instant completedAt() {
    return completedAt;
  }
}
