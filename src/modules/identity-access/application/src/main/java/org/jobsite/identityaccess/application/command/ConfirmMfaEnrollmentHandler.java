package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.Mappings;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** {@link ConfirmMfaEnrollmentCommand}: a valid code enables MFA and logs {@code MFA_ENABLED}. */
public final class ConfirmMfaEnrollmentHandler
    implements CommandHandler<ConfirmMfaEnrollmentCommand, Void> {

  private final IdentityToolkit kit;

  public ConfirmMfaEnrollmentHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<ConfirmMfaEnrollmentCommand> commandType() {
    return ConfirmMfaEnrollmentCommand.class;
  }

  @Override
  public Result<Void> handle(ConfirmMfaEnrollmentCommand c) {
    Result<UserAccount> account = kit.accountOf(c.actor());
    if (account.isFailure()) {
      return Result.failure(account.error());
    }
    Result<Void> confirmed = kit.idp().confirmTotpEnrollment(account.value().id(), c.code());
    if (confirmed.isFailure()) {
      return Result.failure(
          Mappings.idpError(confirmed.error(), IdentityAccessErrors.mfaCodeInvalid()));
    }
    account.value().enableMfa();
    kit.accounts().save(account.value());
    kit.accessLog().success(AccessEventType.MFA_ENABLED, account.value().id(), null);
    return Result.success();
  }
}
