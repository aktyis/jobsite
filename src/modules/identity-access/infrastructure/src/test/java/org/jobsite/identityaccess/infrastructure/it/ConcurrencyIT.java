package org.jobsite.identityaccess.infrastructure.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.ExtendSessionCommand;
import org.jobsite.identityaccess.application.command.LogInCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.LogOutCommand;
import org.jobsite.identityaccess.application.command.VerifyActivationCodeCommand;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** P3-BC01-CR-B1 / B2: no lost OTP attempts, no lost login failures, no 500 on a race. */
class ConcurrencyIT extends InfrastructureIntegrationTest {

  private static final String PASSWORD = "Passw0rd";
  private static final int THREADS = 20;
  private static final AtomicInteger SEQ = new AtomicInteger();

  @Autowired private IdentityProvider identityProvider;
  @Autowired private CommandBus commandBus;
  @Autowired private JdbcClient jdbc;

  @Test
  @DisplayName(
      "P3-BC01-CR-B1 20 parallel wrong activation codes: the challenge is invalidated at max attempts and the right code is refused afterwards")
  void parallelWrongOtpCodes() throws Exception {
    String mobile = newMobile();
    UserAccountId id = create(newEmail(), mobile);

    List<Result<Void>> results =
        parallel(() -> commandBus.send(new VerifyActivationCodeCommand(mobile, "000000")));

    assertThat(results).noneMatch(Result::isSuccess);
    assertThat(results)
        .extracting(r -> r.error().code())
        .containsOnly("IDENTITY_ACCESS_OTP_INVALID", "IDENTITY_ACCESS_OTP_ATTEMPTS_EXCEEDED")
        .contains("IDENTITY_ACCESS_OTP_ATTEMPTS_EXCEEDED");
    assertThat(
            jdbc.sql(
                    "SELECT count(*) FROM identity_access.otp_challenge WHERE user_account_id = :id"
                        + " AND invalidated_at IS NOT NULL AND consumed_at IS NULL"
                        + " AND attempt_count = max_attempts")
                .param("id", id.value())
                .query(Long.class)
                .single())
        .isEqualTo(1);

    Result<Void> right =
        commandBus.send(
            new VerifyActivationCodeCommand(mobile, InfrastructureTestApplication.CODE));
    assertThat(right.isFailure()).isTrue();
    assertThat(status(id)).isEqualTo("PENDING_ACTIVATION");
  }

  @Test
  @DisplayName(
      "P3-BC01-CR-B2 20 parallel wrong passwords: every call answers, the account locks at the threshold with one AccountLocked, then even the right password gets ACCOUNT_LOCKED")
  void parallelWrongPasswords() throws Exception {
    String email = newEmail();
    String mobile = newMobile();
    UserAccountId id = create(email, mobile);
    assertThat(
            commandBus
                .send(new VerifyActivationCodeCommand(mobile, InfrastructureTestApplication.CODE))
                .isSuccess())
        .isTrue();

    List<Result<LogInOutcome>> results =
        parallel(
            () -> commandBus.send(new LogInCommand(email, "Wrong0pass".toCharArray(), null, null)));

    assertThat(results).noneMatch(Result::isSuccess);
    assertThat(results)
        .extracting(r -> r.error().code())
        .isSubsetOf("IDENTITY_ACCESS_INVALID_CREDENTIALS", "IDENTITY_ACCESS_ACCOUNT_LOCKED");
    assertThat(status(id)).isEqualTo("LOCKED");
    assertThat(
            jdbc.sql(
                    "SELECT count(*) FROM identity_access.outbox WHERE aggregate_id = :id"
                        + " AND event_type LIKE '%AccountLocked%'")
                .param("id", id.value().toString())
                .query(Long.class)
                .single())
        .isEqualTo(1);

    Result<LogInOutcome> right =
        commandBus.send(new LogInCommand(email, PASSWORD.toCharArray(), null, null));
    assertThat(right.error().code()).isEqualTo("IDENTITY_ACCESS_ACCOUNT_LOCKED");
  }

  @Test
  @DisplayName(
      "P3-BC01-CR-B1 a logout racing parallel session extensions stays ended (a stale touch never reopens a session)")
  void logoutRacesExtend() throws Exception {
    String email = newEmail();
    String mobile = newMobile();
    UserAccountId id = create(email, mobile);
    commandBus.send(new VerifyActivationCodeCommand(mobile, InfrastructureTestApplication.CODE));
    assertThat(commandBus.send(new LogInCommand(email, PASSWORD.toCharArray(), null, null)).value())
        .isInstanceOf(LogInOutcome.Authenticated.class);
    SessionId sid =
        new SessionId(
            jdbc.sql(
                    "SELECT session_id FROM identity_access.user_session WHERE user_account_id ="
                        + " :id")
                .param("id", id.value())
                .query(UUID.class)
                .single());
    AtomicInteger n = new AtomicInteger();

    List<Result<?>> results =
        parallel(() ->
            n.getAndIncrement() == THREADS / 2
                ? commandBus.send(new LogOutCommand(sid))
                : commandBus.send(new ExtendSessionCommand(sid)));

    assertThat(results).hasSize(THREADS);
    assertThat(
            jdbc.sql(
                    "SELECT count(*) FROM identity_access.user_session WHERE session_id = :s"
                        + " AND ended_at IS NOT NULL")
                .param("s", sid.value())
                .query(Long.class)
                .single())
        .isEqualTo(1);
    assertThat(commandBus.send(new ExtendSessionCommand(sid)).isFailure()).isTrue();
  }

  private UserAccountId create(String email, String mobile) {
    Result<UserAccountId> created =
        identityProvider.createUserAccount(
            new CreateUserAccountRequest(
                AccountType.SEEKER,
                Role.JOB_SEEKER,
                email,
                mobile,
                PASSWORD.toCharArray(),
                Language.AR));
    assertThat(created.isSuccess()).isTrue();
    return created.value();
  }

  private String status(UserAccountId id) {
    return jdbc.sql("SELECT status FROM identity_access.user_account WHERE user_account_id = :id")
        .param("id", id.value())
        .query(String.class)
        .single();
  }

  private static <T> List<T> parallel(Callable<T> call) throws Exception {
    CyclicBarrier start = new CyclicBarrier(THREADS);
    ExecutorService pool = Executors.newFixedThreadPool(THREADS);
    try {
      List<Future<T>> futures = new ArrayList<>();
      for (int i = 0; i < THREADS; i++) {
        futures.add(
            pool.submit(() -> {
              start.await(10, TimeUnit.SECONDS);
              return call.call();
            }));
      }
      List<T> results = new ArrayList<>();
      for (Future<T> f : futures) {
        results.add(f.get(60, TimeUnit.SECONDS)); // an exception here is a 500 in production
      }
      return results;
    } finally {
      pool.shutdownNow();
    }
  }

  private static String newEmail() {
    return "infra-it-" + UUID.randomUUID() + "@jobsite.test";
  }

  private static String newMobile() {
    return "+97059"
        + String.format("%07d", (System.nanoTime() + SEQ.incrementAndGet()) % 10_000_000);
  }
}
