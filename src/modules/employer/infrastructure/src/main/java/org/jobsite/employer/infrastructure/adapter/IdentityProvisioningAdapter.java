package org.jobsite.employer.infrastructure.adapter;

import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.port.IdentityProvisioning;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.springframework.dao.OptimisticLockingFailureException;

/** {@link IdentityProvisioning} over the BC-01 {@link IdentityProvider} (package §9.2). */
public final class IdentityProvisioningAdapter implements IdentityProvisioning {

  private static final Map<String, Supplier<Error>> ERRORS =
      Map.of(
          "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION", EmployerErrors::passwordPolicy,
          "IDENTITY_ACCESS_EMAIL_TAKEN", EmployerErrors::emailTaken,
          "IDENTITY_ACCESS_MOBILE_TAKEN", EmployerErrors::mobileTaken,
          "IDENTITY_ACCESS_INVALID_MOBILE", EmployerErrors::invalidMobile,
          "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND", EmployerErrors::userAccountNotFound,
          "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE", EmployerErrors::memberNotEligible,
          "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE", EmployerErrors::identityUnavailable);

  private final IdentityProvider idp;

  public IdentityProvisioningAdapter(IdentityProvider idp) {
    this.idp = Objects.requireNonNull(idp, "idp");
  }

  @Override
  public Result<UserAccountId> createEmployerOwnerAccount(
      String email, String mobileE164, char[] password, Language preferredLanguage) {
    return mapped(() ->
        idp.createUserAccount(
            new CreateUserAccountRequest(
                AccountType.EMPLOYER,
                Role.EMPLOYER_OWNER,
                email,
                mobileE164,
                password,
                preferredLanguage)));
  }

  @Override
  public Result<Void> deleteUnactivatedAccount(UserAccountId id) {
    return mapped(() -> idp.deleteUnactivatedAccount(id));
  }

  @Override
  public Result<Void> grantEmployerRole(UserAccountId target, MembershipRole role) {
    return mapped(() -> idp.grantEmployerRole(target, role(role)));
  }

  @Override
  public Result<Void> revokeEmployerRole(UserAccountId target, MembershipRole role) {
    return mapped(() -> idp.revokeEmployerRole(target, role(role)));
  }

  static Role role(MembershipRole role) {
    return role == MembershipRole.OWNER ? Role.EMPLOYER_OWNER : Role.EMPLOYER_RECRUITER;
  }

  private static <T> Result<T> mapped(Supplier<Result<T>> call) {
    Result<T> r;
    try {
      r = call.get();
    } catch (OptimisticLockingFailureException ex) {
      return Result.failure(EmployerErrors.identityUnavailable());
    }
    if (r.isSuccess()) {
      return r;
    }
    return Result.failure(
        ERRORS.getOrDefault(r.error().code(), EmployerErrors::identityUnavailable).get());
  }
}
