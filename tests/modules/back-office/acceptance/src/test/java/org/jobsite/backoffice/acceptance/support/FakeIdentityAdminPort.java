package org.jobsite.backoffice.acceptance.support;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jobsite.backoffice.domain.model.AccessHistoryItem;
import org.jobsite.backoffice.domain.port.IdentityAdminPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** BC-01 as seen by BC-14. Disable and enable are idempotent; the fake keeps who is disabled. */
public final class FakeIdentityAdminPort extends FakePort implements IdentityAdminPort {

  private final Set<UserAccountId> disabled = new HashSet<>();
  private List<AccessHistoryItem> history = List.of();

  FakeIdentityAdminPort(CallLog log) {
    super("identity", log);
  }

  public void history(List<AccessHistoryItem> items) {
    this.history = List.copyOf(items);
  }

  public boolean isDisabled(UserAccountId user) {
    return disabled.contains(user);
  }

  @Override
  public Result<Void> triggerPasswordReset(UserAccountId target, AdminId admin) {
    return call("triggerPasswordReset", target, target, admin);
  }

  @Override
  public Result<Void> unlockAccount(UserAccountId target, AdminId admin) {
    return call("unlockAccount", target, target, admin);
  }

  @Override
  public Result<Void> disableUserAccount(UserAccountId target, AdminId admin, String reasonCode) {
    Result<Void> r = call("disableUserAccount", target, target, admin, reasonCode);
    if (r.isSuccess()) {
      disabled.add(target);
    }
    return r;
  }

  @Override
  public Result<Void> enableUserAccount(UserAccountId target, AdminId admin) {
    Result<Void> r = call("enableUserAccount", target, target, admin);
    if (r.isSuccess()) {
      disabled.remove(target);
    }
    return r;
  }

  @Override
  public Result<List<AccessHistoryItem>> recentAccessHistory(UserAccountId target, int limit) {
    return call("recentAccessHistory", target, () -> history, target, limit);
  }
}
