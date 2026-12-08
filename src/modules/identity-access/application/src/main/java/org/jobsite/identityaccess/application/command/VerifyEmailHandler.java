package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.SecretTokens;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpChallengeId;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link VerifyEmailCommand} (AC-BC01-10): unknown, used or expired → {@code EMAIL_TOKEN_INVALID}.
 */
public final class VerifyEmailHandler implements CommandHandler<VerifyEmailCommand, Void> {

  private final IdentityToolkit kit;

  public VerifyEmailHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<VerifyEmailCommand> commandType() {
    return VerifyEmailCommand.class;
  }

  @Override
  public Result<Void> handle(VerifyEmailCommand c) {
    Optional<OtpChallenge> challenge =
        SecretTokens.parse(c.token())
            .flatMap(t ->
                kit.otpChallenges()
                    .findById(new OtpChallengeId(t.id()))
                    .filter(ch -> ch.purpose() == OtpPurpose.EMAIL_VERIFICATION)
                    .filter(ch -> ch.matches(t.secret(), kit.hasher()::matches, kit.now())));
    Optional<UserAccount> account =
        challenge.flatMap(ch -> kit.accounts().findById(ch.userAccountId()));
    if (account.isEmpty()) {
      return Result.failure(IdentityAccessErrors.emailTokenInvalid());
    }
    challenge.get().consume(kit.now());
    if (!kit.otpChallenges().consumeIfOpen(challenge.get(), kit.now())) {
      return Result.failure(IdentityAccessErrors.emailTokenInvalid());
    }
    account.get().markEmailVerified();
    kit.accounts().save(account.get());
    kit.accessLog().success(AccessEventType.EMAIL_VERIFIED, account.get().id(), null);
    return Result.success();
  }
}
