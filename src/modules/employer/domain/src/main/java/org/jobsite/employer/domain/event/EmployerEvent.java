package org.jobsite.employer.domain.event;

import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.VerificationMethod;

/**
 * Domain events of the two BC-05 aggregates. The application maps the published ones to the {@code
 * contracts.events} records (package §8.1); member changes feed the {@code membership_change} audit
 * rows only.
 */
public sealed interface EmployerEvent extends DomainEvent {

  EmployerId employerId();

  /** #19. */
  record Registered(EmployerId employerId, Instant occurredAt) implements EmployerEvent {}

  /** #20. */
  record Activated(EmployerId employerId, Instant occurredAt) implements EmployerEvent {}

  /** #21c. */
  record ProfileChanged(EmployerId employerId, List<String> changedFields, Instant occurredAt)
      implements EmployerEvent {
    public ProfileChanged {
      changedFields = List.copyOf(changedFields);
    }
  }

  /** #21a. */
  record Verified(EmployerId employerId, VerificationMethod method, Instant occurredAt)
      implements EmployerEvent {}

  /** #21d (deactivated or banned). */
  record Deactivated(EmployerId employerId, String reason, Instant occurredAt)
      implements EmployerEvent {}

  /** #51. */
  record Reinstated(EmployerId employerId, Instant occurredAt) implements EmployerEvent {}

  /** #50. */
  record VerificationRevoked(EmployerId employerId, String reason, Instant occurredAt)
      implements EmployerEvent {}

  /** #21b, recorded by the verification request. */
  record AutoCheckFailed(EmployerId employerId, String reason, Instant occurredAt)
      implements EmployerEvent {}

  /** #49, recorded by the verification request. */
  record VerificationRejected(EmployerId employerId, String reason, Instant occurredAt)
      implements EmployerEvent {}

  /** Audit only ({@code membership_change ADDED}). */
  record MemberAdded(
      EmployerId employerId,
      UserAccountId userAccountId,
      MembershipRole role,
      UserAccountId actingUserAccountId,
      Instant occurredAt)
      implements EmployerEvent {}

  /** Audit only ({@code membership_change REMOVED}). */
  record MemberRemoved(
      EmployerId employerId,
      UserAccountId userAccountId,
      MembershipRole role,
      UserAccountId actingUserAccountId,
      Instant occurredAt)
      implements EmployerEvent {}
}
