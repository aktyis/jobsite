package org.jobsite.employer.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.port.IdentityProvisioning;

/**
 * Double of the {@code IdentityProvisioning} port (package §9.2). Every call is recorded in order
 * as a readable line ({@code create:<email>}, {@code delete:<id>}, {@code grant:<id>:<ROLE>},
 * {@code revoke:<id>:<ROLE>}); failures are programmable with the already-mapped {@code EMPLOYER_*}
 * codes (the BC-01 code mapping is pinned by the adapter test, Q-BC05-P11).
 */
public final class FakeIdentityProvisioning implements IdentityProvisioning {

  /** One provisioned owner account. The password is copied at call time. */
  public record Created(
      UserAccountId id, String email, String mobile, String password, Language language) {}

  private final AtomicLong next = new AtomicLong(0xA0001L);
  private final List<Created> created = new ArrayList<>();
  private final List<String> calls = new ArrayList<>();
  private Error nextCreateFailure;
  private Error grantFailure;
  private Error revokeFailure;

  @Override
  public synchronized Result<UserAccountId> createEmployerOwnerAccount(
      String email, String mobileE164, char[] password, Language preferredLanguage) {
    calls.add("create:" + email);
    if (nextCreateFailure != null) {
      Error e = nextCreateFailure;
      nextCreateFailure = null;
      return Result.failure(e);
    }
    UserAccountId id =
        new UserAccountId(
            new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | next.getAndIncrement()));
    created.add(
        new Created(
            id,
            email,
            mobileE164,
            password == null ? null : new String(password),
            preferredLanguage));
    return Result.success(id);
  }

  @Override
  public synchronized Result<Void> deleteUnactivatedAccount(UserAccountId id) {
    calls.add("delete:" + id.value());
    return Result.success();
  }

  @Override
  public synchronized Result<Void> grantEmployerRole(UserAccountId target, MembershipRole role) {
    calls.add("grant:" + target.value() + ":" + role);
    return grantFailure != null ? Result.failure(grantFailure) : Result.success();
  }

  @Override
  public synchronized Result<Void> revokeEmployerRole(UserAccountId target, MembershipRole role) {
    calls.add("revoke:" + target.value() + ":" + role);
    return revokeFailure != null ? Result.failure(revokeFailure) : Result.success();
  }

  public synchronized void failNextCreate(Error error) {
    this.nextCreateFailure = error;
  }

  public synchronized void failGrants(Error error) {
    this.grantFailure = error;
  }

  public synchronized void failRevokes(Error error) {
    this.revokeFailure = error;
  }

  public synchronized List<Created> created() {
    return List.copyOf(created);
  }

  public synchronized Created lastCreated() {
    if (created.isEmpty()) {
      throw new AssertionError("no owner account was provisioned");
    }
    return created.get(created.size() - 1);
  }

  /** The provisioning call that created {@code id}. */
  public synchronized Created lastCreatedFor(UserAccountId id) {
    return created.stream()
        .filter(c -> c.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new AssertionError("no account provisioned with id " + id));
  }

  /** Every call in order. */
  public synchronized List<String> calls() {
    return List.copyOf(calls);
  }

  /** Calls whose line starts with {@code prefix} ("create", "delete", "grant", "revoke"). */
  public synchronized List<String> calls(String prefix) {
    return calls.stream().filter(c -> c.startsWith(prefix + ":")).toList();
  }

  public static String grant(UserAccountId id, MembershipRole role) {
    return "grant:" + id.value() + ":" + role;
  }

  public static String revoke(UserAccountId id, MembershipRole role) {
    return "revoke:" + id.value() + ":" + role;
  }

  public static String delete(UserAccountId id) {
    return "delete:" + id.value();
  }
}
