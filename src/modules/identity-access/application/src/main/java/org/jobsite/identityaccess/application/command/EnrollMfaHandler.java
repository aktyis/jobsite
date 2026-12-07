package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.MfaEnrollment;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** {@link EnrollMfaCommand} (AC-BC01-11): any user may enroll TOTP. */
public final class EnrollMfaHandler implements CommandHandler<EnrollMfaCommand, MfaEnrollmentView> {

  private final IdentityToolkit kit;

  public EnrollMfaHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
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
    Result<MfaEnrollment> enrollment = kit.idp().beginTotpEnrollment(account.value().id());
    return enrollment.map(e -> new MfaEnrollmentView(e.otpauthUri(), e.secretForManualEntry()));
  }
}
