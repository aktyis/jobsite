package org.jobsite.identityaccess.application.command.support;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.LoginName;
import org.jobsite.identityaccess.domain.model.SecuritySettings;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.identityaccess.domain.port.ExternalIdentityProvider;
import org.jobsite.identityaccess.domain.port.IdentityMessageSender;
import org.jobsite.identityaccess.domain.port.OtpCodeGenerator;
import org.jobsite.identityaccess.domain.port.SecretHasher;
import org.jobsite.identityaccess.domain.repository.AccessLogRepository;
import org.jobsite.identityaccess.domain.repository.MfaEnrollmentTicketRepository;
import org.jobsite.identityaccess.domain.repository.OtpChallengeRepository;
import org.jobsite.identityaccess.domain.repository.UserAccountRepository;
import org.jobsite.identityaccess.domain.repository.UserSessionRepository;

/**
 * Everything a BC-01 handler needs, built once by {@code IdentityAccessApplicationModule} from the
 * module dependencies (the handlers do not see the application root package, R13).
 */
public record IdentityToolkit(
    UserAccountRepository accounts,
    OtpChallengeRepository otpChallenges,
    UserSessionRepository sessions,
    MfaEnrollmentTicketRepository mfaTickets,
    AccessLogRepository accessLogRepository,
    SecuritySettingsProvider settingsProvider,
    ExternalIdentityProvider idp,
    IdentityMessageSender sender,
    OtpCodeGenerator otpCodes,
    SecretHasher hasher,
    Clock clock,
    IdGenerator ids,
    EventPublisher events,
    MessageContextHolder messageContext,
    URI publicBaseUrl,
    AccessLogWriter accessLog,
    IndependentUnit independent,
    SecretTokens tokens) {

  public IdentityToolkit {
    Objects.requireNonNull(accounts, "accounts");
    Objects.requireNonNull(otpChallenges, "otpChallenges");
    Objects.requireNonNull(sessions, "sessions");
    Objects.requireNonNull(mfaTickets, "mfaTickets");
    Objects.requireNonNull(accessLogRepository, "accessLogRepository");
    Objects.requireNonNull(settingsProvider, "settingsProvider");
    Objects.requireNonNull(idp, "idp");
    Objects.requireNonNull(sender, "sender");
    Objects.requireNonNull(otpCodes, "otpCodes");
    Objects.requireNonNull(hasher, "hasher");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
    Objects.requireNonNull(messageContext, "messageContext");
    Objects.requireNonNull(publicBaseUrl, "publicBaseUrl");
    Objects.requireNonNull(accessLog, "accessLog");
    Objects.requireNonNull(independent, "independent");
    Objects.requireNonNull(tokens, "tokens");
  }

  public Instant now() {
    return clock.instant();
  }

  public SecuritySettings settings() {
    return settingsProvider.current();
  }

  /** The account with this email or mobile; empty for a malformed or unknown login name. */
  public Optional<UserAccount> findByLoginName(String loginName) {
    LoginName name = new LoginName(loginName);
    Optional<UserAccount> byEmail = name.email().flatMap(accounts::findByEmail);
    return byEmail.isPresent() ? byEmail : name.mobile().flatMap(accounts::findByMobile);
  }

  /** The account of a USER actor; {@code ACCOUNT_NOT_FOUND} otherwise. */
  public Result<UserAccount> accountOf(Actor actor) {
    if (actor == null || actor.type() != ActorType.USER) {
      return Result.failure(IdentityAccessErrors.accountNotFound());
    }
    return find(actor.userAccountId());
  }

  /** The account or {@code ACCOUNT_NOT_FOUND}. */
  public Result<UserAccount> find(UserAccountId id) {
    return accounts
        .findById(id)
        .map(Result::success)
        .orElseGet(() -> Result.failure(IdentityAccessErrors.accountNotFound()));
  }

  /** The account id of the caller in the current message context, {@code null} if not a user. */
  public UserAccountId callerAccountId() {
    Actor actor = messageContext.current().actor();
    return actor.type() == ActorType.USER ? actor.userAccountId() : null;
  }
}
