package org.jobsite.buildingblocks.testing;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Ready-made {@link Actor}s for tests (Foundations §5.9, §8). Employer roles carry only the user
 * account: the employer id is never part of the actor, a handler resolves it through the membership
 * port (§8.3).
 */
public final class TestActors {

  /** Account used by the no-argument back-office actors. */
  public static final UserAccountId ADMIN_ACCOUNT =
      new UserAccountId(UUID.fromString("00000000-0000-4000-a000-00000000ad01"));

  private TestActors() {}

  /** A USER with the given roles. */
  public static Actor user(UserAccountId account, boolean mfaVerified, Role... roles) {
    Objects.requireNonNull(account, "account");
    return Actor.user(account, Set.of(roles), mfaVerified);
  }

  /** A job seeker (role JOB_SEEKER, no MFA). */
  public static Actor jobSeeker(UserAccountId account) {
    return user(account, false, Role.JOB_SEEKER);
  }

  /** An employer owner (role EMPLOYER_OWNER, no MFA). */
  public static Actor employerOwner(UserAccountId account) {
    return user(account, false, Role.EMPLOYER_OWNER);
  }

  /** An employer recruiter (role EMPLOYER_RECRUITER, no MFA). */
  public static Actor employerRecruiter(UserAccountId account) {
    return user(account, false, Role.EMPLOYER_RECRUITER);
  }

  /** A partner user (role PARTNER, no MFA). */
  public static Actor partner(UserAccountId account) {
    return user(account, false, Role.PARTNER);
  }

  /** An ADMIN on {@link #ADMIN_ACCOUNT} with the given MFA state. */
  public static Actor admin(boolean mfaVerified) {
    return admin(ADMIN_ACCOUNT, mfaVerified);
  }

  /** An ADMIN on the given account with the given MFA state. */
  public static Actor admin(UserAccountId account, boolean mfaVerified) {
    return user(account, mfaVerified, Role.ADMIN);
  }

  /** A VERIFICATION_OFFICER on {@link #ADMIN_ACCOUNT}. */
  public static Actor verificationOfficer(boolean mfaVerified) {
    return user(ADMIN_ACCOUNT, mfaVerified, Role.VERIFICATION_OFFICER);
  }

  /** A CONTENT_EDITOR on {@link #ADMIN_ACCOUNT}. */
  public static Actor contentEditor(boolean mfaVerified) {
    return user(ADMIN_ACCOUNT, mfaVerified, Role.CONTENT_EDITOR);
  }

  /** A MATCHING_POLICY_OWNER on {@link #ADMIN_ACCOUNT}. */
  public static Actor matchingPolicyOwner(boolean mfaVerified) {
    return user(ADMIN_ACCOUNT, mfaVerified, Role.MATCHING_POLICY_OWNER);
  }

  /** The unauthenticated caller. */
  public static Actor guest() {
    return Actor.guest();
  }

  /** The system actor (event handlers, scheduled jobs). */
  public static Actor system() {
    return Actor.system();
  }
}
