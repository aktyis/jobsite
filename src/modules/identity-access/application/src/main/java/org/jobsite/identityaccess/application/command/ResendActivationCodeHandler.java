package org.jobsite.identityaccess.application.command;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.OtpIssuer;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.OtpResendPolicy;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link ResendActivationCodeCommand} (AC-BC01-06, 07): unknown mobile → Success, nothing sent
 * (INV-BC01-08); otherwise rate limited per {@link OtpResendPolicy}, then a new code invalidates
 * the open one.
 */
public final class ResendActivationCodeHandler
    implements CommandHandler<ResendActivationCodeCommand, Void> {

  private final IdentityToolkit kit;
  private final OtpIssuer otp;

  public ResendActivationCodeHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.otp = new OtpIssuer(kit);
  }

  @Override
  public Class<ResendActivationCodeCommand> commandType() {
    return ResendActivationCodeCommand.class;
  }

  @Override
  public Result<Void> handle(ResendActivationCodeCommand c) {
    Result<MobileNumber> mobile = MobileNumber.of(c.mobile());
    Optional<UserAccount> found =
        mobile.isSuccess() ? kit.accounts().findByMobile(mobile.value()) : Optional.empty();
    if (found.isEmpty() || found.get().status() != AccountStatus.PENDING_ACTIVATION) {
      return Result.success();
    }
    UserAccount account = found.get();
    Instant now = kit.now();
    List<Instant> recent =
        kit
            .otpChallenges()
            .findIssuedSince(
                account.id(), OtpPurpose.ACCOUNT_ACTIVATION, OtpResendPolicy.windowStart(now))
            .stream()
            .map(OtpChallenge::issuedAt)
            .toList();
    Result<Void> allowed = OtpResendPolicy.mayResend(kit.settings().otp(), recent, now);
    if (allowed.isFailure()) {
      return allowed;
    }
    OtpCode code = otp.issue(account.id(), OtpPurpose.ACCOUNT_ACTIVATION);
    kit.sender().sendActivationCode(account.mobile(), code, account.preferredLanguage());
    return Result.success();
  }
}
