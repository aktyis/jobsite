package org.jobsite.identityaccess.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.backoffice.contracts.events.SystemSettingChanged;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.application.IdentityAccessApplicationModule;
import org.jobsite.identityaccess.application.IdentityAccessDependencies;
import org.jobsite.identityaccess.application.command.CompleteFirstLoginMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.CreateStaffAccountCommand;
import org.jobsite.identityaccess.application.command.LogInCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.ResetPasswordCommand;
import org.jobsite.identityaccess.application.command.VerifyActivationCodeCommand;
import org.jobsite.identityaccess.application.process.IdentityPurgeRunner;
import org.jobsite.identityaccess.application.query.SearchAccessLog;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.contracts.api.ContactLookup;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.api.IdentityAdministration;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;

/**
 * BC-01 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * IdentityAccessApplicationModule.handlers(new IdentityAccessDependencies(...))} on an {@link
 * InMemoryBus}, repositories replaced by the in-memory fakes of this package, the four outbound
 * ports by the §13.2 doubles, {@link MutableClock}, {@link SequentialIdGenerator} and a
 * module-bound {@link RecordingEventPublisher}. The public APIs {@link IdentityProvider} and {@link
 * ContactLookup} are the module's own facades over the same bus (K-47 provider rule).
 *
 * <p>Every helper uses public commands, queries, facades or subscriber deliveries only; no domain
 * object is constructed by a test.
 */
public final class IdentityHarness {

  /** Fixed start instant of the clock. */
  public static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");

  public static final ModuleId MODULE = new ModuleId("identity-access");
  public static final String DELETION_SUBSCRIBER =
      "identity-access.AccountDeletionRequestedSubscriber";
  public static final String SETTING_SUBSCRIBER = "identity-access.SystemSettingChangedSubscriber";

  /** Code returned by the OTP generator unless a test queues another one. */
  public static final String CODE = "123456";

  /** Satisfies the default policy (min 8, upper, lower, digit). */
  public static final String PASSWORD = "Passw0rd";

  public static final String NEW_PASSWORD = "N3wSecret";
  public static final String VALID_TOTP = FakeExternalIdentityProvider.VALID_TOTP;
  public static final URI PUBLIC_BASE_URL = URI.create("https://jobsite.test");
  public static final String SOURCE_IP = "203.0.113.7";
  public static final String USER_AGENT = "acceptance-test/1.0";

  /** ADMIN with MFA on {@link TestActors#ADMIN_ACCOUNT}. */
  public static final Actor ADMIN = TestActors.admin(true);

  public static final UserAccountId ADMIN_ACCOUNT = TestActors.ADMIN_ACCOUNT;

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);

  public final InMemoryUserAccountRepository accounts = new InMemoryUserAccountRepository();
  public final InMemoryOtpChallengeRepository otpChallenges = new InMemoryOtpChallengeRepository();
  public final InMemoryUserSessionRepository sessions = new InMemoryUserSessionRepository();
  public final InMemoryMfaEnrollmentTicketRepository mfaTickets =
      new InMemoryMfaEnrollmentTicketRepository();
  public final InMemoryAccessLogRepository accessLog = new InMemoryAccessLogRepository();
  public final InMemorySecuritySettingRepository settings = new InMemorySecuritySettingRepository();

  public final FakeExternalIdentityProvider idp = new FakeExternalIdentityProvider();
  public final RecordingMessageSender sender = new RecordingMessageSender();
  public final ScriptedOtpCodeGenerator otpCodes = new ScriptedOtpCodeGenerator(CODE);
  public final Sha256SecretHasher hasher = new Sha256SecretHasher();
  public final FakeMessageContextHolder context = new FakeMessageContextHolder();

  public final IdentityAccessDependencies deps =
      new IdentityAccessDependencies(
          accounts,
          otpChallenges,
          sessions,
          mfaTickets,
          accessLog,
          settings,
          idp,
          sender,
          otpCodes,
          hasher,
          clock,
          ids,
          events,
          context,
          PUBLIC_BASE_URL);

  public final InMemoryBus bus = InMemoryBus.of(IdentityAccessApplicationModule.handlers(deps));
  public final IdentityProvider identityProvider =
      IdentityAccessApplicationModule.identityProvider(bus, bus);

  public final IdentityAdministration identityAdministration =
      IdentityAccessApplicationModule.identityAdministration(bus, bus);
  public final ContactLookup contactLookup = IdentityAccessApplicationModule.contactLookup(bus);
  public final IdentityPurgeRunner purgeRunner =
      IdentityAccessApplicationModule.purgeRunner(deps, bus);

  /** Envelopes of upstream events (#8, #39), ids far from the module's own sequence. */
  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  public IdentityHarness() {
    context.delegateTo(bus);
  }

  // ------------------------------------------------------------------ provisioning

  public static CreateUserAccountRequest seekerRequest(String email, String mobile) {
    return new CreateUserAccountRequest(
        AccountType.SEEKER, Role.JOB_SEEKER, email, mobile, PASSWORD.toCharArray(), Language.AR);
  }

  public Result<UserAccountId> createSeeker(String email, String mobile) {
    return identityProvider.createUserAccount(seekerRequest(email, mobile));
  }

  public UserAccountId givenPendingSeeker(String email, String mobile) {
    Result<UserAccountId> r = createSeeker(email, mobile);
    assertThat(r.isSuccess()).as("seed: create seeker %s -> %s", email, describe(r)).isTrue();
    return r.value();
  }

  public Result<Void> activate(String mobile, String code) {
    return bus.send(new VerifyActivationCodeCommand(mobile, code));
  }

  /** Creates a seeker and activates it with the SMS code (seed step). */
  public UserAccountId givenActiveSeeker(String email, String mobile) {
    UserAccountId id = givenPendingSeeker(email, mobile);
    givenActivated(mobile);
    return id;
  }

  /** Creates an EMPLOYER account with the given initial role (may be null) and activates it. */
  public UserAccountId givenActiveEmployer(String email, String mobile, Role initialRole) {
    Result<UserAccountId> r =
        identityProvider.createUserAccount(
            new CreateUserAccountRequest(
                AccountType.EMPLOYER,
                initialRole,
                email,
                mobile,
                PASSWORD.toCharArray(),
                Language.EN));
    assertThat(r.isSuccess()).as("seed: create employer %s -> %s", email, describe(r)).isTrue();
    givenActivated(mobile);
    return r.value();
  }

  private void givenActivated(String mobile) {
    String code = sender.last(Kind.ACTIVATION_SMS, mobile).code();
    Result<Void> r = activate(mobile, code);
    assertThat(r.isSuccess()).as("seed: activate %s -> %s", mobile, describe(r)).isTrue();
  }

  // ------------------------------------------------------------------ login and sessions

  public Result<LogInOutcome> logIn(String loginName, String password) {
    return bus.send(new LogInCommand(loginName, password.toCharArray(), SOURCE_IP, USER_AGENT));
  }

  /** Logs in without MFA and returns the session id handed to the IdP for the tokens. */
  public SessionId givenSession(String loginName, String password) {
    Result<LogInOutcome> r = logIn(loginName, password);
    assertThat(r.isSuccess()).as("seed: log in %s -> %s", loginName, describe(r)).isTrue();
    assertThat(r.value()).isInstanceOf(LogInOutcome.Authenticated.class);
    return idp.lastIssued().sessionId();
  }

  /** A STAFF account with its own password and a full (MFA-verified) session. */
  public record Staff(UserAccountId id, String email, String mobile, SessionId sessionId) {}

  /**
   * Creates a STAFF account (by ADMIN), sets its password with the SMS code, logs in and completes
   * the first-login TOTP enrollment (seed step).
   */
  public Staff givenStaffWithSession(String email, String mobile, Set<Role> roles) {
    Result<UserAccountId> created =
        bus.send(new CreateStaffAccountCommand(email, mobile, roles, Language.EN, ADMIN));
    assertThat(created.isSuccess()).as("seed: staff %s -> %s", email, describe(created)).isTrue();
    givenPasswordSetWithSmsCode(email, mobile, PASSWORD);
    Result<LogInOutcome> login = logIn(email, PASSWORD);
    assertThat(login.isSuccess()).as("seed: staff login -> %s", describe(login)).isTrue();
    String token = ((LogInOutcome.MfaEnrollmentRequired) login.value()).mfaEnrollmentToken();
    Result<?> tokens = bus.send(new CompleteFirstLoginMfaEnrollmentCommand(token, VALID_TOTP));
    assertThat(tokens.isSuccess()).as("seed: staff MFA -> %s", describe(tokens)).isTrue();
    return new Staff(created.value(), email, mobile, idp.lastIssued().sessionId());
  }

  /** Uses the last reset SMS sent to {@code mobile} to set {@code password} (seed step). */
  public void givenPasswordSetWithSmsCode(String loginName, String mobile, String password) {
    String code = sender.last(Kind.PASSWORD_RESET_SMS, mobile).code();
    Result<Void> r = bus.send(new ResetPasswordCommand(loginName, code, password.toCharArray()));
    assertThat(r.isSuccess()).as("seed: set password -> %s", describe(r)).isTrue();
  }

  // ------------------------------------------------------------------ access log

  /** Access log entries of one account, newest first (via the public SearchAccessLog query). */
  public List<AccessLogEntryView> accessLogOf(UserAccountId account) {
    Result<org.jobsite.buildingblocks.contracts.Page<AccessLogEntryView>> page =
        bus.ask(
            new SearchAccessLog(
                account,
                null,
                T0.minus(Duration.ofDays(1)),
                clock.instant().plus(Duration.ofDays(1)),
                null,
                0,
                100));
    assertThat(page.isSuccess()).as("search access log -> %s", describe(page)).isTrue();
    return page.value().items();
  }

  /** Event type names of {@link #accessLogOf}. */
  public List<String> accessEventTypesOf(UserAccountId account) {
    return accessLogOf(account).stream().map(AccessLogEntryView::eventType).toList();
  }

  // ------------------------------------------------------------------ upstream events

  /** A new #8 envelope (new eventId and correlationId) for the seeker of {@code account}. */
  public EventEnvelope<AccountDeletionRequested> deletionRequested(UserAccountId account) {
    return envelopes.envelope(
        new AccountDeletionRequested(JobSeekerId.forUserAccount(account), clock.instant()));
  }

  public Result<Void> deliver(EventEnvelope<AccountDeletionRequested> envelope) {
    return bus.deliver(DELETION_SUBSCRIBER, envelope);
  }

  /** Delivers a #39 {@code SystemSettingChanged} for {@code key} to the IAM subscriber. */
  public Result<Void> changeSetting(String key, String value) {
    return bus.deliver(
        SETTING_SUBSCRIBER,
        envelopes.envelope(
            new SystemSettingChanged(key, value, AdminId.forUserAccount(ADMIN_ACCOUNT))));
  }

  /** A fresh unknown account id (never created). */
  public static UserAccountId unknownAccount() {
    return new UserAccountId(UUID.fromString("00000000-0000-4000-b000-0000000000ff"));
  }

  /** "Success(value)" or "Failure(CODE: message)" for assertion messages. */
  public static String describe(Result<?> result) {
    return result.isSuccess()
        ? "Success(" + result.value() + ")"
        : "Failure(" + result.error().code() + ": " + result.error().message() + ")";
  }
}
