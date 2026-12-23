package org.jobsite.applicationtracking.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.policy.ApplicationVisibilityPolicy;
import org.jobsite.applicationtracking.domain.port.EmployerMembershipPort;
import org.jobsite.applicationtracking.domain.repository.ApplicantVisibilityRepository;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Who may see an application as an employer: membership of the acting user, the employer match
 * (done by the aggregate) and the visibility rules (purged, hidden applicant). Anything that fails
 * is a plain {@code _NOT_FOUND}: no hint that the application exists (Foundations section 9.1).
 */
final class EmployerAccess {

  private final EmployerMembershipPort memberships;
  private final ApplicantVisibilityRepository visibility;
  private final ApplicationVisibilityPolicy policy = new ApplicationVisibilityPolicy();

  EmployerAccess(EmployerMembershipPort memberships, ApplicantVisibilityRepository visibility) {
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.visibility = Objects.requireNonNull(visibility, "visibility");
  }

  /** The employer the actor works for; empty for a non-user or a user without membership. */
  Optional<EmployerId> employerOf(Actor actor) {
    if (actor.userAccountId() == null) {
      return Optional.empty();
    }
    return memberships.employerOf(actor.userAccountId());
  }

  /** Whether the application is visible to employers at all (not purged, applicant not hidden). */
  boolean isVisible(Application application) {
    boolean hidden =
        application.jobSeekerId() != null
            && visibility.find(application.jobSeekerId()).map(v -> v.hidden()).orElse(false);
    return policy.isVisibleToEmployer(application, hidden);
  }

  /** The acting employer when the actor may handle the application, else the failure. */
  Result<EmployerId> authorize(Actor actor, Application application) {
    Optional<EmployerId> employer = employerOf(actor);
    if (employer.isEmpty()
        || !employer.get().equals(application.employerId())
        || !isVisible(application)) {
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    return Result.success(employer.get());
  }
}
