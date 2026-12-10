package org.jobsite.employer.acceptance.support;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;

/**
 * Fake {@link VerificationRequestRepository}: a map by id in insertion order. It mirrors the
 * partial unique index {@code uq_verification_open} (INV-07) on {@code add} and keeps the worker
 * lease ({@code claimed_until}, Q-BC05-P03) beside the aggregates: {@link #claimAutoCheckBatch}
 * returns {@code AUTO_CHECK_PENDING} requests whose lease is absent or expired and leases them;
 * saving a request in any other state drops its lease.
 *
 * <p>{@link #findMisalignedEmployerIds} returns a SUPERSET: every employer that has a request (the
 * reconciler must tolerate aligned candidates; {@code SyncEmployerVerificationStatus} is a no-op
 * for them). The real misalignment query is the JPA adapter's (plan S8).
 *
 * <p>Fault injection: {@link #unreachable} makes every read of the requests of one employer throw
 * (except the claim), so a worker "crashes" before {@code RecordAutoCheckResult} (T-BC05-A32).
 */
public final class InMemoryVerificationRequestRepository implements VerificationRequestRepository {

  private static final Set<VerificationState> OPEN =
      EnumSet.of(
          VerificationState.AUTO_CHECK_PENDING,
          VerificationState.MANUAL_REVIEW,
          VerificationState.CONTACTED);

  private final Map<VerificationRequestId, VerificationRequest> byId = new LinkedHashMap<>();
  private final Map<VerificationRequestId, Instant> claimedUntil = new HashMap<>();
  private final Set<EmployerId> unreachable = new HashSet<>();

  @Override
  public synchronized Optional<VerificationRequest> findById(VerificationRequestId id) {
    VerificationRequest r = byId.get(id);
    if (r != null) {
      guard(r.employerId());
    }
    return Optional.ofNullable(r);
  }

  @Override
  public synchronized Optional<VerificationRequest> findOpenByEmployer(EmployerId employerId) {
    guard(employerId);
    return byId.values().stream()
        .filter(r -> r.employerId().equals(employerId) && OPEN.contains(r.state()))
        .findFirst();
  }

  @Override
  public synchronized Optional<VerificationRequest> findLatestByEmployer(EmployerId employerId) {
    guard(employerId);
    VerificationRequest latest = null;
    for (VerificationRequest r : byId.values()) {
      if (r.employerId().equals(employerId)
          && (latest == null || !r.openedAt().isBefore(latest.openedAt()))) {
        latest = r;
      }
    }
    return Optional.ofNullable(latest);
  }

  @Override
  public synchronized Result<Void> add(VerificationRequest request) {
    boolean openExists =
        byId.values().stream()
            .anyMatch(r ->
                r.employerId().equals(request.employerId())
                    && OPEN.contains(r.state())
                    && !r.id().equals(request.id()));
    if (openExists && OPEN.contains(request.state())) {
      return Result.failure(Error.conflict(Codes.VERIFICATION_OPEN_EXISTS, "uq_verification_open"));
    }
    byId.put(request.id(), request);
    return Result.success();
  }

  @Override
  public synchronized Result<Void> save(VerificationRequest request) {
    byId.put(request.id(), request);
    if (request.state() != VerificationState.AUTO_CHECK_PENDING) {
      claimedUntil.remove(request.id());
    }
    return Result.success();
  }

  @Override
  public synchronized List<VerificationRequest> claimAutoCheckBatch(
      int limit, Instant now, Duration lease) {
    List<VerificationRequest> claimed = new ArrayList<>();
    for (VerificationRequest r : byId.values()) {
      if (claimed.size() >= limit) {
        break;
      }
      Instant until = claimedUntil.get(r.id());
      if (r.state() == VerificationState.AUTO_CHECK_PENDING
          && (until == null || until.isBefore(now))) {
        claimedUntil.put(r.id(), now.plus(lease));
        claimed.add(r);
      }
    }
    return claimed;
  }

  @Override
  public synchronized List<EmployerId> findMisalignedEmployerIds(int limit) {
    Set<EmployerId> ids = new LinkedHashSet<>();
    for (VerificationRequest r : byId.values()) {
      ids.add(r.employerId());
    }
    return ids.stream().limit(limit).toList();
  }

  private void guard(EmployerId employerId) {
    if (unreachable.contains(employerId)) {
      throw new IllegalStateException(
          "simulated: verification store unreachable for " + employerId.value());
    }
  }

  public synchronized void unreachable(EmployerId employerId) {
    unreachable.add(employerId);
  }

  public synchronized void reachable(EmployerId employerId) {
    unreachable.remove(employerId);
  }

  /** All requests of one employer, in insertion order (read-back, no fault injection). */
  public synchronized List<VerificationRequest> of(EmployerId employerId) {
    return byId.values().stream().filter(r -> r.employerId().equals(employerId)).toList();
  }
}
