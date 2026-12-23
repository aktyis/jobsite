package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.DomainEventTranslator;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.OtpAttempts;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link VerifyActivationCodeCommand} (worked slice §14.1, AC-BC01-04..06): an unknown or malformed
 * mobile gives the same {@code OTP_INVALID} as a wrong code (INV-BC01-08). A wrong code's attempt
 * count and {@code OTP_FAILED} row are saved in an independent unit (§14.1 step 2).
 */
public final class VerifyActivationCodeHandler
    implements CommandHandler<VerifyActivationCodeCommand, Void> {

  private final IdentityToolkit kit;

  public VerifyActivationCodeHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<VerifyActivationCodeCommand> commandType() {
    return VerifyActivationCodeCommand.class;
  }

  @Override
  public Result<Void> handle(VerifyActivationCodeCommand c) {
    Result<MobileNumber> mobile = MobileNumber.of(c.mobile());
    Optional<UserAccount> found =
        mobile.isSuccess() ? kit.accounts().findByMobile(mobile.value()) : Optional.empty();
    if (found.isEmpty() || found.get().status() != AccountStatus.PENDING_ACTIVATION) {
      return Result.failure(IdentityAccessErrors.otpInvalid());
    }
    UserAccount account = found.get();
    Optional<OtpChallenge> open =
        kit.otpChallenges().findOpen(account.id(), OtpPurpose.ACCOUNT_ACTIVATION);
    if (open.isEmpty()) {
      return Result.failure(IdentityAccessErrors.otpInvalid());
    }
    OtpChallenge challenge = open.get();
    int attemptsBefore = challenge.attemptCount();
    Result<Void> verified = challenge.verify(c.code(), kit.hasher()::matches, kit.now());
    if (verified.isFailure()) {
      return kit.independent()
          .run(() -> {
            Result<Void> stored = OtpAttempts.recordWrong(kit, challenge, attemptsBefore, verified);
            kit.accessLog()
                .failure(AccessEventType.OTP_FAILED, account.id(), stored.error().code());
            return stored;
          });
    }
    if (!kit.otpChallenges().consumeIfOpen(challenge, kit.now())) {
      return Result.failure(IdentityAccessErrors.otpInvalid());
    }
    Result<Void> activated = account.activate(kit.now());
    if (activated.isFailure()) {
      return activated;
    }
    kit.accounts().save(account);
    DomainEventTranslator.publish(account, kit.events());
    kit.accessLog().success(AccessEventType.OTP_VERIFIED, account.id(), null);
    return Result.success();
  }
}
