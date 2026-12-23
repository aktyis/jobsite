package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.Mappings;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.MfaEnrollment;
import org.jobsite.identityaccess.domain.model.MfaEnrollmentTicket;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** {@link BeginFirstLoginMfaEnrollmentCommand} (AC-BC01-12): the ticket stays usable. */
public final class BeginFirstLoginMfaEnrollmentHandler
    implements CommandHandler<BeginFirstLoginMfaEnrollmentCommand, MfaEnrollmentView> {

  private final IdentityToolkit kit;

  public BeginFirstLoginMfaEnrollmentHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<BeginFirstLoginMfaEnrollmentCommand> commandType() {
    return BeginFirstLoginMfaEnrollmentCommand.class;
  }

  @Override
  public Result<MfaEnrollmentView> handle(BeginFirstLoginMfaEnrollmentCommand c) {
    Result<MfaEnrollmentTicket> ticket = Tickets.usable(kit, c.mfaEnrollmentToken());
    if (ticket.isFailure()) {
      return Result.failure(ticket.error());
    }
    if (kit.accounts()
        .findById(ticket.value().userAccountId())
        .map(UserAccount::mfaEnabled)
        .orElse(true)) {
      return Result.failure(IdentityAccessErrors.mfaEnrollmentTokenInvalid());
    }
    Result<MfaEnrollment> enrollment =
        kit.idp().beginTotpEnrollment(ticket.value().userAccountId());
    if (enrollment.isFailure()) {
      return Result.failure(
          Mappings.idpError(enrollment.error(), IdentityAccessErrors.mfaEnrollmentTokenInvalid()));
    }
    return Result.success(
        new MfaEnrollmentView(
            enrollment.value().otpauthUri(), enrollment.value().secretForManualEntry()));
  }
}
