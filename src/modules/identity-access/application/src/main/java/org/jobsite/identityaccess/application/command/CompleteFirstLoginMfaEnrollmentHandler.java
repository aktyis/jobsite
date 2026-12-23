package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.Mappings;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.MfaEnrollmentTicket;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link CompleteFirstLoginMfaEnrollmentCommand} (AC-BC01-12, 37): a valid code enables MFA,
 * consumes the ticket and issues tokens with MFA verified; a wrong code → {@code MFA_CODE_INVALID}.
 */
public final class CompleteFirstLoginMfaEnrollmentHandler
    implements CommandHandler<CompleteFirstLoginMfaEnrollmentCommand, IssuedTokens> {

  private final IdentityToolkit kit;
  private final SessionStarter sessions;

  public CompleteFirstLoginMfaEnrollmentHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.sessions = new SessionStarter(kit);
  }

  @Override
  public Class<CompleteFirstLoginMfaEnrollmentCommand> commandType() {
    return CompleteFirstLoginMfaEnrollmentCommand.class;
  }

  @Override
  public Result<IssuedTokens> handle(CompleteFirstLoginMfaEnrollmentCommand c) {
    Result<MfaEnrollmentTicket> ticket = Tickets.usable(kit, c.mfaEnrollmentToken());
    if (ticket.isFailure()) {
      return Result.failure(ticket.error());
    }
    Result<UserAccount> account = kit.find(ticket.value().userAccountId());
    if (account.isFailure() || account.value().mfaEnabled()) {
      return Result.failure(IdentityAccessErrors.mfaEnrollmentTokenInvalid());
    }
    Result<Void> allowed = account.value().canLogIn(kit.now());
    if (allowed.isFailure()) {
      return Result.failure(allowed.error());
    }
    Result<Void> confirmed = kit.idp().confirmTotpEnrollment(account.value().id(), c.code());
    if (confirmed.isFailure()) {
      return Result.failure(
          Mappings.idpError(confirmed.error(), IdentityAccessErrors.mfaCodeInvalid()));
    }
    ticket.value().consume(kit.now());
    if (!kit.mfaTickets().consumeIfOpen(ticket.value())) {
      return Result.failure(IdentityAccessErrors.mfaEnrollmentTokenInvalid());
    }
    account.value().enableMfa();
    Result<IssuedTokens> tokens = sessions.start(account.value(), true, null, null);
    if (tokens.isFailure()) {
      return tokens;
    }
    kit.accessLog().success(AccessEventType.MFA_ENABLED, account.value().id(), null);
    return tokens;
  }
}
