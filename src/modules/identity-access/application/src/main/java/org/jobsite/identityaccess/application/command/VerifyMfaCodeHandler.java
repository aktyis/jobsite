package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.LoginFailures;
import org.jobsite.identityaccess.application.command.support.Mappings;
import org.jobsite.identityaccess.application.command.support.SecretTokens;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpChallengeId;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link VerifyMfaCodeCommand} (AC-BC01-11, 12): a wrong TOTP code counts as a failed login (may
 * lock, #43) and logs {@code MFA_FAILED}; the challenge stays open until it expires or succeeds.
 */
public final class VerifyMfaCodeHandler
    implements CommandHandler<VerifyMfaCodeCommand, IssuedTokens> {

  private final IdentityToolkit kit;
  private final LoginFailures failures;
  private final SessionStarter sessions;

  public VerifyMfaCodeHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.failures = new LoginFailures(kit);
    this.sessions = new SessionStarter(kit);
  }

  @Override
  public Class<VerifyMfaCodeCommand> commandType() {
    return VerifyMfaCodeCommand.class;
  }

  @Override
  public Result<IssuedTokens> handle(VerifyMfaCodeCommand c) {
    Optional<OtpChallenge> challenge =
        SecretTokens.parse(c.mfaChallengeToken())
            .flatMap(t ->
                kit.otpChallenges()
                    .findById(new OtpChallengeId(t.id()))
                    .filter(ch -> ch.purpose() == OtpPurpose.MFA_LOGIN)
                    .filter(ch -> ch.matches(t.secret(), kit.hasher()::matches, kit.now())));
    if (challenge.isEmpty()) {
      return Result.failure(IdentityAccessErrors.mfaCodeInvalid());
    }
    Optional<UserAccount> found = kit.accounts().findById(challenge.get().userAccountId());
    if (found.isEmpty()) {
      return Result.failure(IdentityAccessErrors.mfaCodeInvalid());
    }
    UserAccount account = found.get();
    Result<Void> allowed = account.canLogIn(kit.now());
    if (allowed.isFailure()) {
      return Result.failure(allowed.error());
    }
    Result<Void> totp = kit.idp().verifyTotp(account.id(), c.code());
    if (totp.isFailure()) {
      if (Mappings.isOutage(totp.error())) {
        return Result.failure(IdentityAccessErrors.providerUnavailable());
      }
      failures.count(
          AccessEventType.MFA_FAILED,
          account.id(),
          null,
          null,
          IdentityAccessErrors.MFA_CODE_INVALID);
      return Result.failure(IdentityAccessErrors.mfaCodeInvalid());
    }
    challenge.get().consume(kit.now());
    if (!kit.otpChallenges().consumeIfOpen(challenge.get(), kit.now())) {
      return Result.failure(IdentityAccessErrors.mfaCodeInvalid());
    }
    return sessions.start(account, true, null, null);
  }
}
