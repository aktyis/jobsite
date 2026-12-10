package org.jobsite.jobseekerprofile.integration.support;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;

/**
 * BC-01 {@code IdentityProvider} stub: {@code createUserAccount} returns a fresh random account and
 * records the call; {@code deleteUnactivatedAccount} records the compensation. Every other method
 * is outside BC-04's use and throws.
 */
public final class StubIdentityProvider implements IdentityProvider {

  private final List<UserAccountId> created = new CopyOnWriteArrayList<>();
  private final List<UserAccountId> deleted = new CopyOnWriteArrayList<>();

  @Override
  public Result<UserAccountId> createUserAccount(CreateUserAccountRequest request) {
    UserAccountId id = new UserAccountId(UUID.randomUUID());
    created.add(id);
    return Result.success(id);
  }

  @Override
  public Result<Void> deleteUnactivatedAccount(UserAccountId id) {
    deleted.add(id);
    return Result.success();
  }

  public List<UserAccountId> created() {
    return List.copyOf(created);
  }

  public List<UserAccountId> deleted() {
    return List.copyOf(deleted);
  }

  private static UnsupportedOperationException unused() {
    return new UnsupportedOperationException("not used by BC-04");
  }

  @Override
  public Result<Void> grantEmployerRole(UserAccountId target, Role role) {
    throw unused();
  }

  @Override
  public Result<Void> revokeEmployerRole(UserAccountId target, Role role) {
    throw unused();
  }

  @Override
  public Result<Void> triggerPasswordReset(UserAccountId target, UserAccountId actingAdmin) {
    throw unused();
  }

  @Override
  public Result<Void> unlockAccount(UserAccountId target, UserAccountId actingAdmin) {
    throw unused();
  }

  @Override
  public Result<Void> disableUserAccount(
      UserAccountId target, UserAccountId actingAdmin, String reasonCode) {
    throw unused();
  }

  @Override
  public Result<Void> enableUserAccount(UserAccountId target, UserAccountId actingAdmin) {
    throw unused();
  }

  @Override
  public Result<Void> assignRole(UserAccountId target, Role role, UserAccountId actingAdmin) {
    throw unused();
  }

  @Override
  public Result<Void> revokeRole(UserAccountId target, Role role, UserAccountId actingAdmin) {
    throw unused();
  }

  @Override
  public List<AccessLogEntryView> recentAccessHistory(UserAccountId target, int limit) {
    throw unused();
  }
}
