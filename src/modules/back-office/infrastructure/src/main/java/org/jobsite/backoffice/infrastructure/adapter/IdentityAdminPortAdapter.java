package org.jobsite.backoffice.infrastructure.adapter;

import java.util.List;
import java.util.Objects;
import org.jobsite.backoffice.domain.model.AccessHistoryItem;
import org.jobsite.backoffice.domain.port.IdentityAdminPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.IdentityAdministration;
import org.springframework.beans.factory.ObjectProvider;

/** BC-01 account administration (package 9.2); the acting admin id is the admin account. */
public final class IdentityAdminPortAdapter implements IdentityAdminPort {

  private final ObjectProvider<IdentityAdministration> identity;

  public IdentityAdminPortAdapter(ObjectProvider<IdentityAdministration> identity) {
    this.identity = Objects.requireNonNull(identity, "identity");
  }

  private static final String OWNER = "identity-access";

  @Override
  public Result<Void> triggerPasswordReset(UserAccountId target, AdminId admin) {
    return Upstream.call(
        OWNER, () -> Upstream.get(identity).triggerPasswordReset(target, acting(admin)));
  }

  @Override
  public Result<Void> unlockAccount(UserAccountId target, AdminId admin) {
    return Upstream.call(OWNER, () -> Upstream.get(identity).unlockAccount(target, acting(admin)));
  }

  @Override
  public Result<Void> disableUserAccount(UserAccountId target, AdminId admin, String reasonCode) {
    return Upstream.call(
        OWNER, () -> Upstream.get(identity).disableUserAccount(target, acting(admin), reasonCode));
  }

  @Override
  public Result<Void> enableUserAccount(UserAccountId target, AdminId admin) {
    return Upstream.call(
        OWNER, () -> Upstream.get(identity).enableUserAccount(target, acting(admin)));
  }

  @Override
  public Result<List<AccessHistoryItem>> recentAccessHistory(UserAccountId target, int limit) {
    return Upstream.read(
        OWNER,
        () ->
            Upstream.get(identity).recentAccessHistory(target, limit).stream()
                .map(e ->
                    new AccessHistoryItem(
                        e.entryId(), e.occurredAt(), e.eventType(), e.outcome(), e.detailCode()))
                .toList());
  }

  private static UserAccountId acting(AdminId admin) {
    return new UserAccountId(admin.value());
  }
}
