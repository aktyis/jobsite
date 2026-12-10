package org.jobsite.employer.integration.support;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;

/**
 * Fake of the BC-01 {@link IdentityProvider} contract (frozen, built in wave 1): records the
 * requests BC-05 sends, answers with programmable failures (BC-01 codes) or thrown exceptions, and
 * can hold concurrent callers at a barrier so two transactions pass the local checks together
 * (T-BC05-I03, I07).
 */
public final class FakeIdentityProvider implements IdentityProvider {

  private final List<CreateUserAccountRequest> createRequests = new ArrayList<>();
  private final List<String> calls = new ArrayList<>();
  private volatile Error createFailure;
  private volatile Error grantFailure;
  private volatile RuntimeException grantException;
  private volatile RuntimeException revokeException;
  private volatile Error revokeFailure;
  private volatile CyclicBarrier createBarrier;
  private volatile CyclicBarrier grantBarrier;

  @Override
  public Result<UserAccountId> createUserAccount(CreateUserAccountRequest request) {
    await(createBarrier);
    synchronized (this) {
      createRequests.add(request);
      calls.add("create:" + request.email());
    }
    if (createFailure != null) {
      return Result.failure(createFailure);
    }
    return Result.success(new UserAccountId(UUID.randomUUID()));
  }

  @Override
  public synchronized Result<Void> deleteUnactivatedAccount(UserAccountId id) {
    calls.add("delete:" + id.value());
    return Result.success();
  }

  @Override
  public Result<Void> grantEmployerRole(UserAccountId target, Role role) {
    await(grantBarrier);
    synchronized (this) {
      calls.add("grant:" + target.value() + ":" + role);
    }
    if (grantException != null) {
      throw grantException;
    }
    return grantFailure != null ? Result.failure(grantFailure) : Result.success();
  }

  @Override
  public Result<Void> revokeEmployerRole(UserAccountId target, Role role) {
    synchronized (this) {
      calls.add("revoke:" + target.value() + ":" + role);
    }
    if (revokeException != null) {
      throw revokeException;
    }
    return revokeFailure != null ? Result.failure(revokeFailure) : Result.success();
  }

  @Override
  public Result<Void> triggerPasswordReset(UserAccountId target, UserAccountId actingAdmin) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public Result<Void> unlockAccount(UserAccountId target, UserAccountId actingAdmin) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public Result<Void> disableUserAccount(
      UserAccountId target, UserAccountId actingAdmin, String reasonCode) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public Result<Void> enableUserAccount(UserAccountId target, UserAccountId actingAdmin) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public Result<Void> assignRole(UserAccountId target, Role role, UserAccountId actingAdmin) {
    throw new UnsupportedOperationException("not used by BC-05 (G-XQ-13: grantEmployerRole)");
  }

  @Override
  public Result<Void> revokeRole(UserAccountId target, Role role, UserAccountId actingAdmin) {
    throw new UnsupportedOperationException("not used by BC-05 (G-XQ-13: revokeEmployerRole)");
  }

  @Override
  public List<AccessLogEntryView> recentAccessHistory(UserAccountId target, int limit) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  private static void await(CyclicBarrier barrier) {
    if (barrier == null) {
      return;
    }
    try {
      barrier.await(20, TimeUnit.SECONDS);
    } catch (Exception e) {
      throw new IllegalStateException("barrier not reached", e);
    }
  }

  /** Clears every recorded call and programmed behaviour. */
  public synchronized void reset() {
    createRequests.clear();
    calls.clear();
    createFailure = null;
    grantFailure = null;
    grantException = null;
    revokeFailure = null;
    revokeException = null;
    createBarrier = null;
    grantBarrier = null;
  }

  public void failCreate(Error e) {
    createFailure = e;
  }

  public void failGrant(Error e) {
    grantFailure = e;
  }

  public void throwOnGrant(RuntimeException e) {
    grantException = e;
  }

  public void failRevoke(Error e) {
    revokeFailure = e;
  }

  public void throwOnRevoke(RuntimeException e) {
    revokeException = e;
  }

  /** The next {@code parties} callers of createUserAccount wait for each other. */
  public void holdCreates(int parties) {
    createBarrier = new CyclicBarrier(parties);
  }

  /** The next {@code parties} callers of grantEmployerRole wait for each other. */
  public void holdGrants(int parties) {
    grantBarrier = new CyclicBarrier(parties);
  }

  public synchronized List<CreateUserAccountRequest> createRequests() {
    return List.copyOf(createRequests);
  }

  public synchronized List<String> calls() {
    return List.copyOf(calls);
  }

  public synchronized List<String> calls(String prefix) {
    return calls.stream().filter(c -> c.startsWith(prefix + ":")).toList();
  }
}
