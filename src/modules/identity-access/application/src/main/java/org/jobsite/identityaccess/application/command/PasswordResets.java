package org.jobsite.identityaccess.application.command;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.OtpIssuer;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.OtpResendPolicy;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** Issues and sends a reset code by SMS (AC-BC01-17, 25, 42). */
final class PasswordResets {

  private final IdentityToolkit kit;
  private final OtpIssuer otp;

  PasswordResets(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.otp = new OtpIssuer(kit);
  }

  /** The resend policy for reset codes. */
  Result<Void> mayIssue(UserAccount account) {
    Instant now = kit.now();
    List<Instant> recent =
        kit
            .otpChallenges()
            .findIssuedSince(
                account.id(), OtpPurpose.PASSWORD_RESET, OtpResendPolicy.windowStart(now))
            .stream()
            .map(OtpChallenge::issuedAt)
            .toList();
    return OtpResendPolicy.mayResend(kit.settings().otp(), recent, now);
  }

  void send(UserAccount account) {
    OtpCode code = otp.issue(account.id(), OtpPurpose.PASSWORD_RESET);
    kit.sender().sendPasswordResetCode(account.mobile(), code, account.preferredLanguage());
  }
}
