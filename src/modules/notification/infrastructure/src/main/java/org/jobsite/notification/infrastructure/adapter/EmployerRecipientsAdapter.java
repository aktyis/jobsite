package org.jobsite.notification.infrastructure.adapter;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.port.EmployerRecipientsPort;
import org.springframework.beans.factory.ObjectProvider;

/** BC-05 {@code EmployerMembershipReader} as the {@link EmployerRecipientsPort}, OWNER first. */
public final class EmployerRecipientsAdapter implements EmployerRecipientsPort {

  private static final System.Logger LOG =
      System.getLogger(EmployerRecipientsAdapter.class.getName());

  private final ObjectProvider<EmployerMembershipReader> upstream;

  public EmployerRecipientsAdapter(ObjectProvider<EmployerMembershipReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Result<List<UserAccountId>> memberAccounts(EmployerId employerId) {
    try {
      return Result.success(List.copyOf(upstream.getObject().memberUserAccountIds(employerId)));
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "membership lookup failed: employerId="
              + employerId.value()
              + " error="
              + e.getClass().getSimpleName());
      return Result.failure(NotificationErrors.lookupUnavailable());
    }
  }
}
