package org.jobsite.jobseekerprofile.acceptance.support;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobseekerprofile.domain.port.IdentityProvisioning;

/**
 * Fake of the {@link IdentityProvisioning} port (package §9.2). It speaks the port's language: the
 * adapter has already mapped BC-01 codes to {@code JOB_SEEKER_PROFILE_*} codes, so a scripted
 * failure is a BC-04 error. Records every call at the port boundary (the request is the observable
 * output of the use case towards IAM).
 */
public final class FakeIdentityProvisioning implements IdentityProvisioning {

  /** One {@code createSeekerAccount} call; {@code password} is the array the caller passed. */
  public record Creation(
      String email, String mobile, char[] password, Language language, UserAccountId result) {}

  private final Deque<UserAccountId> nextAccounts = new ArrayDeque<>();
  private final List<Creation> creations = new ArrayList<>();
  private final List<UserAccountId> deletions = new ArrayList<>();
  private Error nextFailure;
  private long sequence = 0xACC0_0000L;

  /** The next created account gets this id (otherwise a sequential one). */
  public void nextAccount(UserAccountId id) {
    nextAccounts.add(Objects.requireNonNull(id, "id"));
  }

  /** The next {@code createSeekerAccount} fails with this error, once. */
  public void failNextCreation(Error error) {
    this.nextFailure = Objects.requireNonNull(error, "error");
  }

  @Override
  public synchronized Result<UserAccountId> createSeekerAccount(
      String email, String mobileE164, char[] password, Language preferredLanguage) {
    if (nextFailure != null) {
      Error e = nextFailure;
      nextFailure = null;
      creations.add(new Creation(email, mobileE164, password, preferredLanguage, null));
      return Result.failure(e);
    }
    UserAccountId id =
        nextAccounts.isEmpty()
            ? new UserAccountId(
                new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | sequence++))
            : nextAccounts.poll();
    creations.add(new Creation(email, mobileE164, password, preferredLanguage, id));
    return Result.success(id);
  }

  @Override
  public synchronized Result<Void> deleteUnactivatedAccount(UserAccountId id) {
    deletions.add(id);
    return Result.success();
  }

  public synchronized List<Creation> creations() {
    return List.copyOf(creations);
  }

  public synchronized List<UserAccountId> deletions() {
    return List.copyOf(deletions);
  }
}
