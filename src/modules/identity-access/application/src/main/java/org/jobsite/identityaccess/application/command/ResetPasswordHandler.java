package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.RawPassword;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link ResetPasswordCommand} (AC-BC01-17, 18, 33): the new password must satisfy the current
 * policy; an unknown login name, wrong, used or expired code all give {@code RESET_CODE_INVALID}
 * (INV-BC01-08). Wrong-code attempts are saved in an independent unit.
 */
public final class ResetPasswordHandler implements CommandHandler<ResetPasswordCommand, Void> {

  private final IdentityToolkit kit;

  public ResetPasswordHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<ResetPasswordCommand> commandType() {
    return ResetPasswordCommand.class;
  }

  @Override
  public Result<Void> handle(ResetPasswordCommand c) {
    RawPassword password = new RawPassword(c.newPassword());
    Result<Void> policy = kit.settings().password().check(password);
    if (policy.isFailure()) {
      return policy;
    }
    Optional<UserAccount> found = kit.findByLoginName(c.loginName());
    Optional<OtpChallenge> open =
        found.flatMap(a -> kit.otpChallenges().findOpen(a.id(), OtpPurpose.PASSWORD_RESET));
    if (open.isEmpty()) {
      return Result.failure(IdentityAccessErrors.resetCodeInvalid());
    }
    UserAccount account = found.get();
    OtpChallenge challenge = open.get();
    Result<Void> verified = challenge.verify(c.code(), kit.hasher()::matches, kit.now());
    if (verified.isFailure()) {
      kit.independent()
          .run(() -> {
            kit.otpChallenges().save(challenge);
            kit.accessLog()
                .failure(
                    AccessEventType.OTP_FAILED,
                    account.id(),
                    IdentityAccessErrors.RESET_CODE_INVALID);
          });
      return Result.failure(IdentityAccessErrors.resetCodeInvalid());
    }
    Result<Void> set = kit.idp().setPassword(account.id(), password);
    if (set.isFailure()) {
      return set;
    }
    kit.otpChallenges().save(challenge);
    kit.accessLog().success(AccessEventType.PASSWORD_RESET_COMPLETED, account.id(), null);
    return Result.success();
  }
}
