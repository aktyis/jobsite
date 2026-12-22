package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.matching.domain.event.MatchingPolicyChanged;

/**
 * The platform matching policy: one aggregate holding the whole version history (package 5.1).
 * Append-only (INV-BC11-04); exactly one version is ACTIVE (INV-BC11-03).
 */
public final class MatchingPolicy extends AggregateRoot<MatchingPolicyId> {

  public static final int MAX_REASON_LENGTH = 500;
  public static final String SEED_REASON = "initial policy";

  private final List<PolicyVersion> versions;

  private MatchingPolicy(List<PolicyVersion> versions, long version) {
    super(MatchingPolicyId.PLATFORM, version);
    this.versions = new ArrayList<>(versions);
  }

  /** Version 1, ACTIVE, without an author. */
  public static MatchingPolicy seed(
      MatchingWeights weights, MatchThreshold threshold, ShortlistSize size, Instant now) {
    PolicyVersion first =
        new PolicyVersion(
            new PolicyVersionNumber(1),
            weights,
            threshold,
            size,
            PolicyStatus.ACTIVE,
            null,
            now,
            SEED_REASON,
            null);
    return new MatchingPolicy(List.of(first), 0L);
  }

  /** Rebuilds the aggregate from storage. */
  public static MatchingPolicy restore(List<PolicyVersion> versions, long version) {
    Objects.requireNonNull(versions, "versions");
    long active = versions.stream().filter(v -> v.status() == PolicyStatus.ACTIVE).count();
    if (active != 1) {
      throw new IllegalArgumentException("exactly one version must be ACTIVE, found " + active);
    }
    return new MatchingPolicy(versions, version);
  }

  /** All versions, oldest first. */
  public List<PolicyVersion> versions() {
    return Collections.unmodifiableList(versions);
  }

  public PolicyVersion activeVersion() {
    for (PolicyVersion v : versions) {
      if (v.status() == PolicyStatus.ACTIVE) {
        return v;
      }
    }
    throw new IllegalStateException("no ACTIVE policy version");
  }

  /** Makes a new version with the given weights and threshold; the shortlist size is kept. */
  public Result<PolicyVersionNumber> adjust(
      MatchingWeights weights, MatchThreshold threshold, String reason, AdminId by, Instant now) {
    if (!validReason(reason)) {
      return Result.failure(MatchingErrors.reasonRequired());
    }
    return Result.success(
        append(weights, threshold, activeVersion().shortlistSize(), reason, by, now, null));
  }

  /** Makes a new version with the values of {@code to}; the history stays untouched. */
  public Result<PolicyVersionNumber> rollBack(
      PolicyVersionNumber to, String reason, AdminId by, Instant now) {
    if (!validReason(reason)) {
      return Result.failure(MatchingErrors.reasonRequired());
    }
    PolicyVersion target = find(to);
    if (target == null) {
      return Result.failure(MatchingErrors.policyVersionNotFound());
    }
    if (target.status() == PolicyStatus.ACTIVE) {
      return Result.failure(MatchingErrors.rollbackTargetActive());
    }
    return Result.success(
        append(target.weights(), target.threshold(), target.shortlistSize(), reason, by, now, to));
  }

  private PolicyVersion find(PolicyVersionNumber number) {
    for (PolicyVersion v : versions) {
      if (v.number().equals(number)) {
        return v;
      }
    }
    return null;
  }

  private PolicyVersionNumber append(
      MatchingWeights weights,
      MatchThreshold threshold,
      ShortlistSize size,
      String reason,
      AdminId by,
      Instant now,
      PolicyVersionNumber rolledBackFrom) {
    PolicyVersion previous = activeVersion();
    PolicyVersionNumber number = previous.number().next();
    versions.set(versions.indexOf(previous), previous.superseded());
    versions.add(
        new PolicyVersion(
            number,
            weights,
            threshold,
            size,
            PolicyStatus.ACTIVE,
            by,
            now,
            reason,
            rolledBackFrom));
    raise(new MatchingPolicyChanged(number, now));
    return number;
  }

  static boolean validReason(String reason) {
    return reason != null && !reason.isBlank() && reason.length() <= MAX_REASON_LENGTH;
  }
}
