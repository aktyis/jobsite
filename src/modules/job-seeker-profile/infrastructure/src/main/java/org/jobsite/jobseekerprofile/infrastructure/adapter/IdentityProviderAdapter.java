package org.jobsite.jobseekerprofile.infrastructure.adapter;

import java.util.Locale;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.port.IdentityProvisioning;

/** {@link IdentityProvisioning} over BC-01 {@link IdentityProvider} (package §9.2). */
public final class IdentityProviderAdapter implements IdentityProvisioning {

  private final IdentityProvider identity;

  public IdentityProviderAdapter(IdentityProvider identity) {
    this.identity = identity;
  }

  @Override
  public Result<UserAccountId> createSeekerAccount(
      String email, String mobileE164, char[] password, Language preferredLanguage) {
    Result<UserAccountId> r;
    try {
      r =
          identity.createUserAccount(
              new CreateUserAccountRequest(
                  AccountType.SEEKER,
                  Role.JOB_SEEKER,
                  email,
                  mobileE164,
                  password,
                  preferredLanguage));
    } catch (RuntimeException e) {
      return Result.failure(JobSeekerProfileErrors.identityUnavailable());
    }
    return r.isSuccess() ? r : Result.failure(map(r.error()));
  }

  /** BC-01 errors in BC-04 codes (package §10 RegisterJobSeeker). */
  static Error map(Error e) {
    String code = e.code().toUpperCase(Locale.ROOT);
    if (e.kind() == ErrorKind.UNAVAILABLE) {
      return JobSeekerProfileErrors.identityUnavailable();
    }
    if (e.kind() == ErrorKind.CONFLICT) {
      return code.contains("MOBILE")
          ? JobSeekerProfileErrors.mobileTaken()
          : JobSeekerProfileErrors.emailTaken();
    }
    if (code.contains("PASSWORD")) {
      return JobSeekerProfileErrors.passwordPolicy();
    }
    if (code.contains("MOBILE")) {
      return JobSeekerProfileErrors.invalidMobile();
    }
    if (code.contains("EMAIL")) {
      return JobSeekerProfileErrors.invalidEmail();
    }
    return e;
  }

  @Override
  public Result<Void> deleteUnactivatedAccount(UserAccountId id) {
    try {
      return identity.deleteUnactivatedAccount(id);
    } catch (RuntimeException e) {
      return Result.failure(JobSeekerProfileErrors.identityUnavailable());
    }
  }
}
