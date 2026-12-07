package org.jobsite.identityaccess.application.command;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.OtpIssuer;
import org.jobsite.identityaccess.application.command.support.SecretTokens;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpChallengeId;
import org.jobsite.identityaccess.domain.model.OtpPolicy;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.OtpResendPolicy;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link RequestEmailVerificationCommand} (AC-BC01-10, 42): a single-use link by email only, built
 * from {@code jobsite.identity-access.public-base-url}; rate limited like codes.
 */
public final class RequestEmailVerificationHandler
    implements CommandHandler<RequestEmailVerificationCommand, Void> {

  /** Path of the verification page under the public base URL. */
  public static final String PATH = "/email-verification";

  private final IdentityToolkit kit;
  private final OtpIssuer otp;

  public RequestEmailVerificationHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.otp = new OtpIssuer(kit);
  }

  @Override
  public Class<RequestEmailVerificationCommand> commandType() {
    return RequestEmailVerificationCommand.class;
  }

  @Override
  public Result<Void> handle(RequestEmailVerificationCommand c) {
    Result<UserAccount> found = kit.accountOf(c.actor());
    if (found.isFailure()) {
      return Result.failure(found.error());
    }
    UserAccount account = found.value();
    if (account.email() == null) {
      return Result.failure(IdentityAccessErrors.invalidTransition());
    }
    Instant now = kit.now();
    OtpPolicy policy = kit.settings().otp();
    List<Instant> recent =
        kit
            .otpChallenges()
            .findIssuedSince(
                account.id(), OtpPurpose.EMAIL_VERIFICATION, OtpResendPolicy.windowStart(now))
            .stream()
            .map(OtpChallenge::issuedAt)
            .toList();
    Result<Void> allowed = OtpResendPolicy.mayResend(policy, recent, now);
    if (allowed.isFailure()) {
      return allowed;
    }
    otp.invalidateOpen(account.id(), OtpPurpose.EMAIL_VERIFICATION);
    SecretTokens.Issued token = kit.tokens().issue(kit.ids().newUuid());
    kit.otpChallenges()
        .save(
            OtpChallenge.issue(
                new OtpChallengeId(token.id()),
                account.id(),
                OtpPurpose.EMAIL_VERIFICATION,
                kit.hasher().hash(token.secret()),
                now,
                policy.ttlOf(OtpPurpose.EMAIL_VERIFICATION),
                policy.maxAttempts()));
    kit.sender()
        .sendEmailVerificationLink(
            account.email(), link(token.token()), account.preferredLanguage());
    return Result.success();
  }

  private URI link(String token) {
    String base = kit.publicBaseUrl().toString();
    if (base.endsWith("/")) {
      base = base.substring(0, base.length() - 1);
    }
    return URI.create(base + PATH + "?token=" + token);
  }
}
