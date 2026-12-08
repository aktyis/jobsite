package org.jobsite.identityaccess.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.support.AccessLogWriter;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.IndependentUnit;
import org.jobsite.identityaccess.application.command.support.SecretTokens;
import org.jobsite.identityaccess.application.command.support.SecuritySettingsProvider;
import org.jobsite.identityaccess.domain.model.AccessLogEntry;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.AccountType;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.RawPassword;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.identityaccess.domain.port.ExternalIdentityProvider;
import org.jobsite.identityaccess.domain.port.IdentityMessageSender;
import org.jobsite.identityaccess.domain.port.OtpCodeGenerator;
import org.jobsite.identityaccess.domain.port.SecretHasher;
import org.jobsite.identityaccess.domain.repository.AccessLogRepository;
import org.jobsite.identityaccess.domain.repository.MfaEnrollmentTicketRepository;
import org.jobsite.identityaccess.domain.repository.OtpChallengeRepository;
import org.jobsite.identityaccess.domain.repository.SecuritySettingRepository;
import org.jobsite.identityaccess.domain.repository.UserAccountRepository;
import org.jobsite.identityaccess.domain.repository.UserSessionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** P3-BC01-CR-B3: lock-first answer, password-first for pending/disabled, every failure counted. */
@Tag("BC-01")
class LogInHandlerTest {

  private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
  private static final String EMAIL = "lina@example.ps";
  private static final String RIGHT = "Passw0rd";

  private final List<AccessLogEntry> log = new ArrayList<>();
  private final List<UserAccountId> verified = new ArrayList<>();
  private final List<UserAccountId> counted = new ArrayList<>();
  private UserAccount stored;
  private int independentRuns;

  @Test
  @DisplayName(
      "P3-BC01-CR-B3 locked + wrong password answers ACCOUNT_LOCKED, still hashes, not counted")
  void lockedWrongPassword() {
    stored = account(AccountStatus.LOCKED, NOW.plus(Duration.ofMinutes(10)));

    Result<LogInOutcome> r = handler().handle(login("Wrong0pass"));

    assertThat(r.error().code()).isEqualTo(IdentityAccessErrors.ACCOUNT_LOCKED);
    assertThat(verified).containsExactly(stored.id());
    assertThat(counted).isEmpty();
    assertThat(log)
        .singleElement()
        .satisfies(e -> assertThat(e.detailCode()).isEqualTo(IdentityAccessErrors.ACCOUNT_LOCKED));
  }

  @Test
  @DisplayName("P3-BC01-CR-B3 locked + right password answers ACCOUNT_LOCKED too (no oracle)")
  void lockedRightPassword() {
    stored = account(AccountStatus.LOCKED, NOW.plus(Duration.ofMinutes(10)));

    assertThat(handler().handle(login(RIGHT)).error().code())
        .isEqualTo(IdentityAccessErrors.ACCOUNT_LOCKED);
    assertThat(counted).isEmpty();
  }

  @Test
  @DisplayName("an active account with a wrong password answers INVALID_CREDENTIALS and is counted")
  void activeWrongPasswordCounted() {
    stored = account(AccountStatus.ACTIVE, null);

    assertThat(handler().handle(login("Wrong0pass")).error().code())
        .isEqualTo(IdentityAccessErrors.INVALID_CREDENTIALS);
    assertThat(counted).containsExactly(stored.id());
    assertThat(stored.failedLoginCount()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "P3-BC01-CR-B3 disabled keeps password-first: wrong → INVALID_CREDENTIALS (counted), right → ACCOUNT_DISABLED")
  void disabledPasswordFirst() {
    stored = account(AccountStatus.DISABLED, null);

    assertThat(handler().handle(login("Wrong0pass")).error().code())
        .isEqualTo(IdentityAccessErrors.INVALID_CREDENTIALS);
    assertThat(counted).containsExactly(stored.id());
    assertThat(handler().handle(login(RIGHT)).error().code())
        .isEqualTo("IDENTITY_ACCESS_ACCOUNT_DISABLED");
  }

  @Test
  @DisplayName("S1 an unknown login still runs a password check and answers INVALID_CREDENTIALS")
  void unknownLoginHashes() {
    stored = null;

    assertThat(handler().handle(login("Wrong0pass")).error().code())
        .isEqualTo(IdentityAccessErrors.INVALID_CREDENTIALS);
    assertThat(verified).hasSize(1);
    assertThat(counted).isEmpty();
    assertThat(independentRuns).isEqualTo(1);
    assertThat(log)
        .singleElement()
        .satisfies(e -> {
          assertThat(e.userAccountId()).isNull();
          assertThat(e.eventType().name()).isEqualTo("LOGIN_FAILED");
          assertThat(e.detailCode()).isEqualTo(IdentityAccessErrors.INVALID_CREDENTIALS);
        });
  }

  @org.junit.jupiter.params.ParameterizedTest(name = "{0}, password {1}")
  @org.junit.jupiter.params.provider.CsvSource({
    "PENDING_ACTIVATION, Passw0rd",
    "PENDING_ACTIVATION, Wrong0pass",
    "DISABLED, Passw0rd",
    "DISABLED, Wrong0pass"
  })
  @DisplayName(
      "P3-BC01-CR-R1 a lock in force on a pending or disabled account answers INVALID_CREDENTIALS whatever the password, hashes, not counted")
  void silentLock(AccountStatus status, String password) {
    stored = account(status, NOW.plus(Duration.ofMinutes(10)));

    assertThat(handler().handle(login(password)).error().code())
        .isEqualTo(IdentityAccessErrors.INVALID_CREDENTIALS);
    assertThat(verified).containsExactly(stored.id());
    assertThat(counted).isEmpty();
    assertThat(log)
        .singleElement()
        .satisfies(e -> assertThat(e.userAccountId()).isEqualTo(stored.id()));
  }

  @Test
  @DisplayName("P3-BC01-CR-R1 once the lock expired a disabled account is password-first again")
  void silentLockExpired() {
    stored = account(AccountStatus.DISABLED, NOW.minusSeconds(1));

    assertThat(handler().handle(login(RIGHT)).error().code())
        .isEqualTo("IDENTITY_ACCESS_ACCOUNT_DISABLED");
  }

  private static LogInCommand login(String password) {
    return new LogInCommand(EMAIL, password.toCharArray(), null, null);
  }

  private static UserAccount account(AccountStatus status, Instant lockedUntil) {
    return UserAccount.builder()
        .id(new UserAccountId(UUID.fromString("00000000-0000-4000-a000-000000000001")))
        .version(1)
        .accountType(AccountType.SEEKER)
        .email(EmailAddress.of(EMAIL).value())
        .mobile(MobileNumber.of("+970599000111").value())
        .preferredLanguage(Language.AR)
        .status(status)
        .failedLoginCount(lockedUntil == null ? 0 : 5)
        .lockedUntil(lockedUntil)
        .createdAt(NOW.minus(Duration.ofDays(1)))
        .build();
  }

  private LogInHandler handler() {
    UserAccountRepository accounts =
        stub(
            UserAccountRepository.class,
            (name, args) ->
                switch (name) {
                  case "findByEmail" -> Optional.ofNullable(stored);
                  case "findByMobile", "findById" -> Optional.ofNullable(stored);
                  case "lockById" -> {
                    counted.add((UserAccountId) args[0]);
                    yield Optional.ofNullable(stored);
                  }
                  case "save" -> null;
                  default -> FALLTHROUGH;
                });
    ExternalIdentityProvider idp =
        stub(
            ExternalIdentityProvider.class,
            (name, args) -> {
              if (!name.equals("verifyPassword")) {
                return FALLTHROUGH;
              }
              verified.add((UserAccountId) args[0]);
              return stored != null && new String(((RawPassword) args[1]).value()).equals(RIGHT)
                  ? Result.success()
                  : Result.failure(IdentityAccessErrors.invalidCredentials());
            });
    AccessLogRepository logRepo =
        stub(
            AccessLogRepository.class,
            (name, args) -> {
              if (name.equals("append")) {
                log.add((AccessLogEntry) args[0]);
                return null;
              }
              return FALLTHROUGH;
            });
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    IdGenerator ids = UUID::randomUUID;
    IndependentUnit inline =
        new IndependentUnit() {
          @Override
          public <T> T run(Supplier<T> work) {
            independentRuns++;
            return work.get();
          }
        };
    return new LogInHandler(
        new IdentityToolkit(
            accounts,
            stub(OtpChallengeRepository.class, null),
            stub(UserSessionRepository.class, null),
            stub(MfaEnrollmentTicketRepository.class, null),
            logRepo,
            new SecuritySettingsProvider(
                stub(
                    SecuritySettingRepository.class,
                    (name, args) -> name.equals("findAll") ? Map.of() : FALLTHROUGH)),
            idp,
            stub(IdentityMessageSender.class, null),
            stub(OtpCodeGenerator.class, null),
            stub(SecretHasher.class, null),
            clock,
            ids,
            stub(EventPublisher.class, null),
            stub(MessageContextHolder.class, null),
            URI.create("http://localhost:8080"),
            new AccessLogWriter(logRepo, clock, ids),
            inline,
            new SecretTokens()));
  }

  private interface Answer {
    Object answer(String method, Object[] args);
  }

  /** Marker: no answer, use the interface default method if there is one. */
  private static final Object FALLTHROUGH = new Object();

  private static <T> T stub(Class<T> type, Answer answer) {
    return type.cast(
        Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] {type},
            (proxy, method, args) -> {
              if (method.getDeclaringClass() == Object.class) {
                return method.getName().equals("toString") ? type.getSimpleName() : null;
              }
              Object result =
                  answer == null
                      ? FALLTHROUGH
                      : answer.answer(method.getName(), args == null ? new Object[0] : args);
              if (result != FALLTHROUGH) {
                return result;
              }
              if (method.isDefault()) {
                return InvocationHandler.invokeDefault(proxy, method, args);
              }
              throw new AssertionError(
                  "unexpected call " + type.getSimpleName() + "." + method.getName());
            }));
  }
}
