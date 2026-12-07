package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.SecretTokens;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.MfaEnrollmentTicket;

/** Resolves a first-login enrollment token ({@code MFA_ENROLLMENT_TOKEN_INVALID} otherwise). */
final class Tickets {

  private Tickets() {}

  static Result<MfaEnrollmentTicket> usable(IdentityToolkit kit, String token) {
    return SecretTokens.parse(token)
        .flatMap(t ->
            kit.mfaTickets()
                .findById(t.id())
                .filter(ticket -> ticket.isUsable(t.secret(), kit.hasher()::matches, kit.now())))
        .map(Result::success)
        .orElseGet(() -> Result.failure(IdentityAccessErrors.mfaEnrollmentTokenInvalid()));
  }
}
