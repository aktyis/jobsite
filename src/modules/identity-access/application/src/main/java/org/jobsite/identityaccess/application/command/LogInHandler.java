package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.LoginFailures;
import org.jobsite.identityaccess.application.command.support.Mappings;
import org.jobsite.identityaccess.application.command.support.OtpIssuer;
import org.jobsite.identityaccess.application.command.support.SecretTokens;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.MfaEnrollmentTicket;
import org.jobsite.identityaccess.domain.model.MfaPolicy;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpChallengeId;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.RawPassword;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link LogInCommand} (UC2, AC-BC01-08, 09, 12, 19, 20): unknown login name and wrong password
 * give the same error and comparable timing (INV-BC01-08). The password is always checked; a lock
 * in force answers {@code ACCOUNT_LOCKED} whatever the password (P3-BC01-CR-B3); otherwise a wrong
 * password counts towards the lockout in an independent unit (INV-BC01-07), then the account state
 * is checked.
 */
public final class LogInHandler implements CommandHandler<LogInCommand, LogInOutcome> {

  private final IdentityToolkit kit;
  private final LoginFailures failures;
  private final SessionStarter sessions;
  private final OtpIssuer otp;

  public LogInHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.failures = new LoginFailures(kit);
    this.sessions = new SessionStarter(kit);
    this.otp = new OtpIssuer(kit);
  }

  @Override
  public Class<LogInCommand> commandType() {
    return LogInCommand.class;
  }

  @Override
  public Result<LogInOutcome> handle(LogInCommand c) {
    Optional<UserAccount> found = kit.findByLoginName(c.loginName());
    RawPassword password = new RawPassword(c.password());
    if (found.isEmpty()) {
      // comparable timing for unknown login names (S1, INV-BC01-08): the IdP still hashes
      kit.idp().verifyPassword(UserAccountId.newId(kit.ids()), password);
      // P3-BC01-CR-R2: an unknown name is logged too (user null), in an independent unit
      failures.logOnly(
          AccessEventType.LOGIN_FAILED,
          null,
          c.sourceIp(),
          c.userAgent(),
          IdentityAccessErrors.INVALID_CREDENTIALS);
      return Result.failure(IdentityAccessErrors.invalidCredentials());
    }
    UserAccount account = found.get();
    Result<Void> checked = kit.idp().verifyPassword(account.id(), password);
    if (checked.isFailure() && Mappings.isOutage(checked.error())) {
      return Result.failure(IdentityAccessErrors.providerUnavailable());
    }
    if (account.isLocked(kit.now())) {
      // P3-BC01-CR-B3: a lock answers the same whatever the password (no oracle, not counted)
      failures.logOnly(
          AccessEventType.LOGIN_FAILED,
          account.id(),
          c.sourceIp(),
          c.userAgent(),
          IdentityAccessErrors.ACCOUNT_LOCKED);
      return Result.failure(IdentityAccessErrors.accountLocked());
    }
    if (account.isLockedSilently(kit.now())) {
      // P3-BC01-CR-R1: same answer as an unknown name, whatever the password; not counted
      failures.logOnly(
          AccessEventType.LOGIN_FAILED,
          account.id(),
          c.sourceIp(),
          c.userAgent(),
          IdentityAccessErrors.INVALID_CREDENTIALS);
      return Result.failure(IdentityAccessErrors.invalidCredentials());
    }
    if (checked.isFailure()) {
      failures.count(
          AccessEventType.LOGIN_FAILED,
          account.id(),
          c.sourceIp(),
          c.userAgent(),
          IdentityAccessErrors.INVALID_CREDENTIALS);
      return Result.failure(IdentityAccessErrors.invalidCredentials());
    }
    Result<Void> allowed = account.canLogIn(kit.now());
    if (allowed.isFailure()) {
      failures.logOnly(
          AccessEventType.LOGIN_FAILED,
          account.id(),
          c.sourceIp(),
          c.userAgent(),
          allowed.error().code());
      return Result.failure(allowed.error());
    }
    if (MfaPolicy.requiresMfa(account.roles()) && !account.mfaEnabled()) {
      SecretTokens.Issued token = kit.tokens().issue(kit.ids().newUuid());
      kit.mfaTickets()
          .save(
              MfaEnrollmentTicket.issue(
                  token.id(), account.id(), kit.hasher().hash(token.secret()), kit.now()));
      return Result.success(new LogInOutcome.MfaEnrollmentRequired(token.token()));
    }
    if (account.mfaEnabled()) {
      otp.invalidateOpen(account.id(), OtpPurpose.MFA_LOGIN);
      SecretTokens.Issued token = kit.tokens().issue(kit.ids().newUuid());
      kit.otpChallenges()
          .save(
              OtpChallenge.issue(
                  new OtpChallengeId(token.id()),
                  account.id(),
                  OtpPurpose.MFA_LOGIN,
                  kit.hasher().hash(token.secret()),
                  kit.now(),
                  kit.settings().otp().ttlOf(OtpPurpose.MFA_LOGIN),
                  Integer.MAX_VALUE));
      return Result.success(new LogInOutcome.MfaRequired(token.token()));
    }
    return sessions
        .start(account, false, c.sourceIp(), c.userAgent())
        .map(LogInOutcome.Authenticated::new);
  }
}
