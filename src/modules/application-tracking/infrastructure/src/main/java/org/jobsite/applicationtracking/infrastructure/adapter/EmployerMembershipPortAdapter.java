package org.jobsite.applicationtracking.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.port.EmployerMembershipPort;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerMembershipView;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-05 {@code EmployerMembershipReader} as the {@link EmployerMembershipPort}: a user whose role
 * is neither OWNER nor RECRUITER is no member; the employer status is ignored. The upstream bean is
 * resolved at call time.
 */
public final class EmployerMembershipPortAdapter implements EmployerMembershipPort {

  private static final System.Logger LOG =
      System.getLogger(EmployerMembershipPortAdapter.class.getName());

  private static final Set<String> ROLES = Set.of("OWNER", "RECRUITER");

  private final ObjectProvider<EmployerMembershipReader> upstream;

  public EmployerMembershipPortAdapter(ObjectProvider<EmployerMembershipReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public boolean isMember(UserAccountId user, EmployerId employer) {
    return employerOf(user).filter(employer::equals).isPresent();
  }

  @Override
  public Optional<EmployerId> employerOf(UserAccountId user) {
    Optional<EmployerMembershipView> found;
    try {
      found = upstream.getObject().findByUserAccountId(user);
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "employer membership module failed: error=" + e.getClass().getSimpleName());
      throw new ResultFailureException(ApplicationTrackingErrors.upstreamUnavailable());
    }
    return found
        .filter(v -> v.role() != null && ROLES.contains(v.role()))
        .map(EmployerMembershipView::employerId);
  }
}
