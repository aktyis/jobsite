package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.LoginFailures;
import org.jobsite.identityaccess.application.command.support.Mappings;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.MfaEnrollment;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link EnrollMfaCommand} (AC-BC01-11, AC-BC01-43): any user may enroll TOTP. A re-enrollment (MFA
 * already enabled) needs a valid, unreplayed current TOTP code first (INV-BC01-22): a missing code
 * fails {@code MFA_CODE_INVALID} without being counted; a wrong or replayed code is a failed MFA
 * attempt (INV-BC01-07: {@code MFA_FAILED}, may lock, #43) and answers {@code ACCOUNT_LOCKED} when
 * it locked the account; a locked account answers {@code ACCOUNT_LOCKED}; an IdP outage answers
 * {@code PROVIDER_UNAVAILABLE} and is never counted. No pending secret is created on any failure.
 */
public final class EnrollMfaHandler implements CommandHandler<EnrollMfaCommand, MfaEnrollmentView> {

  private final IdentityToolkit kit;
  private final LoginFailures failures;

  public EnrollMfaHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.failures = new LoginFailures(kit);
  }

  @Override
  public Class<EnrollMfaCommand> commandType() {
    return EnrollMfaCommand.class;
  }

  @Override
  public Result<MfaEnrollmentView> handle(EnrollMfaCommand c) {
    Result<UserAccount> account = kit.accountOf(c.actor());
    if (account.isFailure()) {
      return Result.failure(account.error());
    }
    if (account.value().mfaEnabled()) {
      Result<Void> proven = proveCurrentFactor(account.value(), c.currentCode());
      if (proven.isFailure()) {
        return Result.failure(proven.error());
      }
    }
    Result<MfaEnrollment> enrollment = kit.idp().beginTotpEnrollment(account.value().id());
    return enrollment.map(e -> new MfaEnrollmentView(e.otpauthUri(), e.secretForManualEntry()));
  }

  /** INV-BC01-22: the current TOTP code of the confirmed factor, with replay protection. */
  private Result<Void> proveCurrentFactor(UserAccount account, String currentCode) {
    if (account.isLocked(kit.now())) {
      return Result.failure(IdentityAccessErrors.accountLocked());
    }
    if (currentCode == null || currentCode.isBlank()) {
      return Result.failure(IdentityAccessErrors.mfaCodeInvalid());
    }
    Result<Void> totp = kit.idp().verifyTotp(account.id(), currentCode);
    if (totp.isSuccess()) {
      return totp;
    }
    if (Mappings.isOutage(totp.error())) {
      return Result.failure(IdentityAccessErrors.providerUnavailable());
    }
    boolean locked =
        failures.count(
            AccessEventType.MFA_FAILED,
            account.id(),
            null,
            null,
            IdentityAccessErrors.MFA_CODE_INVALID);
    return Result.failure(
        locked ? IdentityAccessErrors.accountLocked() : IdentityAccessErrors.mfaCodeInvalid());
  }
}
