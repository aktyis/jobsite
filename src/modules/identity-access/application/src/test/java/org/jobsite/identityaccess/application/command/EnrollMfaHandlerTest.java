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
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.support.AccessLogWriter;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.IndependentUnit;
import org.jobsite.identityaccess.application.command.support.SecretTokens;
import org.jobsite.identityaccess.application.command.support.SecuritySettingsProvider;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccessLogEntry;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.AccountType;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.MfaEnrollment;
import org.jobsite.identityaccess.domain.model.MobileNumber;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** G-W1-BC01-REENROLL (INV-BC01-22, AC-BC01-43): EnrollMfaHandler re-enrollment proof. */
@Tag("BC-01")
class EnrollMfaHandlerTest {

  private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
  private static final UserAccountId ID =
      new UserAccountId(UUID.fromString("00000000-0000-4000-a000-000000000001"));
  private static final String VALID = "123456";
  private static final String WRONG = "000000";

  private final List<AccessLogEntry> log = new ArrayList<>();
  private final List<String> totpChecked = new ArrayList<>();
  private final List<IntegrationEvent> published = new ArrayList<>();
  private int begun;
  private int counted;
  private boolean idpDown;
  private UserAccount stored;

  @Test
  @DisplayName("AC-BC01-43 a first enrollment needs no code and does not check one")
  void firstEnrollmentNoCode() {
    stored = account(false, AccountStatus.ACTIVE, 0, null);

    Result<MfaEnrollmentView> r = handler().handle(command(null));

    assertThat(r.isSuccess()).isTrue();
    assertThat(r.value().otpauthUri()).isEqualTo("otpauth://totp/x");
    assertThat(r.value().secretForManualEntry()).isEqualTo("SECRET");
    assertThat(begun).isEqualTo(1);
    assertThat(totpChecked).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC01-43 a first enrollment ignores a given (wrong) code: not checked, not counted")
  void firstEnrollmentIgnoresCode() {
    stored = account(false, AccountStatus.ACTIVE, 0, null);

    assertThat(handler().handle(command(WRONG)).isSuccess()).isTrue();

    assertThat(totpChecked).isEmpty();
    assertThat(counted).isZero();
    assertThat(log).isEmpty();
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "   "})
  @DisplayName(
      "INV-BC01-22 re-enrollment with a missing code fails MFA_CODE_INVALID, not counted, no pending secret")
  void missingCode(String code) {
    stored = account(true, AccountStatus.ACTIVE, 0, null);

    Result<MfaEnrollmentView> r = handler().handle(command(code));

    assertThat(r.error().code()).isEqualTo(IdentityAccessErrors.MFA_CODE_INVALID);
    assertThat(totpChecked).isEmpty();
    assertThat(counted).isZero();
    assertThat(log).isEmpty();
    assertThat(begun).isZero();
  }

  @Test
  @DisplayName(
      "INV-BC01-22 re-enrollment with a wrong code fails MFA_CODE_INVALID, counts once, logs MFA_FAILED, no pending secret")
  void wrongCodeCounted() {
    stored = account(true, AccountStatus.ACTIVE, 0, null);

    Result<MfaEnrollmentView> r = handler().handle(command(WRONG));

    assertThat(r.error().code()).isEqualTo(IdentityAccessErrors.MFA_CODE_INVALID);
    assertThat(totpChecked).containsExactly(WRONG);
    assertThat(counted).isEqualTo(1);
    assertThat(stored.failedLoginCount()).isEqualTo(1);
    assertThat(begun).isZero();
    assertThat(log)
        .singleElement()
        .satisfies(e -> {
          assertThat(e.eventType()).isEqualTo(AccessEventType.MFA_FAILED);
          assertThat(e.userAccountId()).isEqualTo(ID);
          assertThat(e.detailCode()).isEqualTo(IdentityAccessErrors.MFA_CODE_INVALID);
        });
    assertThat(published).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-BC01-07 the wrong code at the threshold locks the account and answers ACCOUNT_LOCKED with one #43")
  void wrongCodeAtThresholdLocks() {
    stored = account(true, AccountStatus.ACTIVE, 4, null);

    Result<MfaEnrollmentView> r = handler().handle(command(WRONG));

    assertThat(r.error().code()).isEqualTo(IdentityAccessErrors.ACCOUNT_LOCKED);
    assertThat(stored.status()).isEqualTo(AccountStatus.LOCKED);
    assertThat(published).singleElement().isInstanceOf(AccountLocked.class);
    assertThat(log)
        .extracting(AccessLogEntry::eventType)
        .containsExactly(AccessEventType.MFA_FAILED, AccessEventType.ACCOUNT_LOCKED);
    assertThat(begun).isZero();
  }

  @Test
  @DisplayName("INV-BC01-22 the valid current code starts the re-enrollment; nothing counted")
  void validCodeStarts() {
    stored = account(true, AccountStatus.ACTIVE, 2, null);

    Result<MfaEnrollmentView> r = handler().handle(command(VALID));

    assertThat(r.isSuccess()).isTrue();
    assertThat(totpChecked).containsExactly(VALID);
    assertThat(begun).isEqualTo(1);
    assertThat(counted).isZero();
    assertThat(log).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC01-43 a LOCKED account answers ACCOUNT_LOCKED even with a valid code; nothing checked or counted")
  void lockedAccount() {
    stored = account(true, AccountStatus.LOCKED, 5, NOW.plus(Duration.ofMinutes(10)));

    Result<MfaEnrollmentView> r = handler().handle(command(VALID));

    assertThat(r.error().code()).isEqualTo(IdentityAccessErrors.ACCOUNT_LOCKED);
    assertThat(totpChecked).isEmpty();
    assertThat(counted).isZero();
    assertThat(begun).isZero();
  }

  @Test
  @DisplayName("a lock that has expired no longer blocks the re-enrollment")
  void expiredLock() {
    stored = account(true, AccountStatus.LOCKED, 5, NOW.minusSeconds(1));

    assertThat(handler().handle(command(VALID)).isSuccess()).isTrue();
    assertThat(begun).isEqualTo(1);
  }

  @Test
  @DisplayName("INV-BC01-07 an IdP outage answers PROVIDER_UNAVAILABLE and is never counted")
  void outageNotCounted() {
    stored = account(true, AccountStatus.ACTIVE, 4, null);
    idpDown = true;

    Result<MfaEnrollmentView> r = handler().handle(command(VALID));

    assertThat(r.error().code()).isEqualTo(IdentityAccessErrors.PROVIDER_UNAVAILABLE);
    assertThat(counted).isZero();
    assertThat(log).isEmpty();
    assertThat(begun).isZero();
    assertThat(stored.failedLoginCount()).isEqualTo(4);
  }

  @Test
  @DisplayName("a non-user actor fails ACCOUNT_NOT_FOUND")
  void systemActor() {
    stored = account(true, AccountStatus.ACTIVE, 0, null);

    Result<MfaEnrollmentView> r = handler().handle(new EnrollMfaCommand(Actor.system(), VALID));

    assertThat(r.error().code()).isEqualTo(IdentityAccessErrors.accountNotFound().code());
    assertThat(begun).isZero();
  }

  @Test
  @DisplayName("INV-BC01-14 the command's toString never prints the code")
  void toStringHidesCode() {
    assertThat(command(VALID).toString()).doesNotContain(VALID);
  }

  // ------------------------------------------------------------------ fixtures

  private static EnrollMfaCommand command(String code) {
    return new EnrollMfaCommand(Actor.user(ID, Set.of(Role.JOB_SEEKER), true), code);
  }

  private static UserAccount account(
      boolean mfa, AccountStatus status, int failures, Instant lockedUntil) {
    return UserAccount.builder()
        .id(ID)
        .version(1)
        .accountType(AccountType.SEEKER)
        .email(EmailAddress.of("lina@example.ps").value())
        .mobile(MobileNumber.of("+970599000111").value())
        .preferredLanguage(Language.AR)
        .status(status)
        .mfaEnabled(mfa)
        .failedLoginCount(failures)
        .lockedUntil(lockedUntil)
        .createdAt(NOW.minus(Duration.ofDays(1)))
        .build();
  }

  private EnrollMfaHandler handler() {
    UserAccountRepository accounts =
        stub(
            UserAccountRepository.class,
            (name, args) ->
                switch (name) {
                  case "findById" -> Optional.ofNullable(stored);
                  case "lockById" -> {
                    counted++;
                    yield Optional.ofNullable(stored);
                  }
                  case "save" -> null;
                  default -> FALLTHROUGH;
                });
    ExternalIdentityProvider idp =
        stub(
            ExternalIdentityProvider.class,
            (name, args) ->
                switch (name) {
                  case "verifyTotp" -> {
                    if (idpDown) {
                      yield Result.failure(Error.unavailable("X_DOWN", "down"));
                    }
                    totpChecked.add((String) args[1]);
                    yield VALID.equals(args[1])
                        ? Result.success()
                        : Result.failure(IdentityAccessErrors.mfaCodeInvalid());
                  }
                  case "beginTotpEnrollment" -> {
                    begun++;
                    yield Result.success(new MfaEnrollment("otpauth://totp/x", "SECRET"));
                  }
                  default -> FALLTHROUGH;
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
    EventPublisher events =
        stub(
            EventPublisher.class,
            (name, args) -> {
              if (name.equals("publish")) {
                published.add((IntegrationEvent) args[0]);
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
            return work.get();
          }
        };
    return new EnrollMfaHandler(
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
            events,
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
