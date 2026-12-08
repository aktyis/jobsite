package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.OtpIssuer;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccountType;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.LoginIdentity;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.identityaccess.domain.service.UserAccountFactory;

/** Validation shared by account creation and staff creation (package §10). */
final class AccountProvisioning {

  private final IdentityToolkit kit;
  private final OtpIssuer otp;

  AccountProvisioning(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.otp = new OtpIssuer(kit);
  }

  /** {@code INVALID_EMAIL} / {@code INVALID_MOBILE}, else the identity. */
  Result<LoginIdentity> identity(String email, String mobile) {
    Result<EmailAddress> e = EmailAddress.of(email);
    if (e.isFailure()) {
      return Result.failure(e.error());
    }
    Result<MobileNumber> m = MobileNumber.of(mobile);
    if (m.isFailure()) {
      return Result.failure(m.error());
    }
    return Result.success(new LoginIdentity(e.value(), m.value()));
  }

  /** {@code EMAIL_TAKEN} / {@code MOBILE_TAKEN} over non-purged accounts (INV-BC01-01). */
  Result<Void> free(LoginIdentity identity) {
    if (kit.accounts().findByEmail(identity.email()).isPresent()) {
      return Result.failure(IdentityAccessErrors.emailTaken());
    }
    if (kit.accounts().findByMobile(identity.mobile()).isPresent()) {
      return Result.failure(IdentityAccessErrors.mobileTaken());
    }
    return Result.success();
  }

  /** Creates a STAFF account with a set-password SMS (AC-BC01-37, AC-BC01-41). */
  Result<UserAccountId> createStaff(
      String email, String mobile, Set<Role> roles, Language language, UserAccountId actor) {
    Result<LoginIdentity> identity = identity(email, mobile);
    if (identity.isFailure()) {
      return Result.failure(identity.error());
    }
    UserAccountId id = UserAccountId.newId(kit.ids());
    Result<UserAccount> created =
        UserAccountFactory.create(
            id, AccountType.STAFF, identity.value(), language, roles, kit.now());
    if (created.isFailure()) {
      return Result.failure(created.error());
    }
    Result<Void> free = free(identity.value());
    if (free.isFailure()) {
      return Result.failure(free.error());
    }
    Result<Void> idp = kit.idp().createUser(id, identity.value(), null);
    if (idp.isFailure()) {
      return Result.failure(idp.error());
    }
    UserAccount account = created.value();
    Result<Void> added = kit.accounts().add(account);
    if (added.isFailure()) {
      deleteOrphan(kit, id);
      return Result.failure(added.error());
    }
    OtpCode code = otp.issue(id, OtpPurpose.PASSWORD_RESET);
    kit.sender().sendPasswordResetCode(account.mobile(), code, account.preferredLanguage());
    kit.accessLog().success(AccessEventType.STAFF_ACCOUNT_CREATED, id, actor);
    return Result.success(id);
  }

  /**
   * Best effort after a lost uniqueness race (arch S-2): removes the IdP user just created so no
   * orphan stays in a remote IdP. The command still fails and rolls back, so an exception here
   * (e.g. a local IdP sharing the aborted transaction) is logged, never thrown.
   */
  static void deleteOrphan(IdentityToolkit kit, UserAccountId id) {
    try {
      kit.idp().deleteUser(id);
    } catch (RuntimeException e) {
      System.getLogger(AccountProvisioning.class.getName())
          .log(System.Logger.Level.DEBUG, "orphan IdP user cleanup skipped", e);
    }
  }
}
