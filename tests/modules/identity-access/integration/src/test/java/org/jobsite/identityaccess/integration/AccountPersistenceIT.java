package org.jobsite.identityaccess.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.VerifyActivationCodeCommand;
import org.jobsite.identityaccess.contracts.api.ContactDetails;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.integration.support.IdentityAccessIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

/**
 * Slice S1 — persistence of accounts, uniqueness mapping and the outbox in the same transaction as
 * the activation (T-BC01-I02, I03; Foundations §10.5 round trip and outbox checks).
 */
class AccountPersistenceIT extends IdentityAccessIntegrationTest {

  private static final String INSERT_ACCOUNT =
      "INSERT INTO identity_access.user_account (user_account_id, account_type, email, mobile,"
          + " preferred_language, status, created_at, version)"
          + " VALUES (:id, 'SEEKER', :email, :mobile, 'ar', :status, now(), 0)";

  @Test
  @DisplayName(
      "Foundations §10.5 round trip: a created account reads back through ContactLookup with every field; activation persists mobileVerified")
  void roundTrip() {
    Login pending = givenPendingAccount(AccountType.SEEKER, Role.JOB_SEEKER);

    assertThat(contactLookup.findContact(pending.id()))
        .contains(
            new ContactDetails(
                pending.id(), pending.email(), false, pending.mobile(), false, Language.AR));
    assertThat(status(pending.id())).isEqualTo("PENDING_ACTIVATION");
    assertThat(
            count(
                "SELECT count(*) FROM identity_access.role_assignment WHERE user_account_id = ? AND role = 'JOB_SEEKER'",
                pending.id().value()))
        .isOne();

    assertSuccess(commandBus.send(new VerifyActivationCodeCommand(pending.mobile(), CODE)));

    assertThat(status(pending.id())).isEqualTo("ACTIVE");
    assertThat(contactLookup.findContact(pending.id()).orElseThrow().mobileVerified()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC01-I02 AC-BC01-02 two rows with the same email violate ux_user_account_email; rows with a null email (purged) do not")
  void emailUniqueIndex() {
    String email = newEmail();
    jdbc.sql(INSERT_ACCOUNT)
        .param("id", UUID.randomUUID())
        .param("email", email)
        .param("mobile", newMobile())
        .param("status", "ACTIVE")
        .update();

    assertThatThrownBy(() ->
            jdbc.sql(INSERT_ACCOUNT)
                .param("id", UUID.randomUUID())
                .param("email", email)
                .param("mobile", newMobile())
                .param("status", "ACTIVE")
                .update())
        .isInstanceOf(DuplicateKeyException.class)
        .hasMessageContaining("ux_user_account_email");
    for (int i = 0; i < 2; i++) {
      jdbc.sql(INSERT_ACCOUNT)
          .param("id", UUID.randomUUID())
          .param("email", null, java.sql.Types.VARCHAR)
          .param("mobile", null, java.sql.Types.VARCHAR)
          .param("status", "PURGED")
          .update();
    }
  }

  @Test
  @DisplayName(
      "T-BC01-I02 AC-BC01-02 an email taken in the database is reported as IDENTITY_ACCESS_EMAIL_TAKEN (also when two registrations race)")
  void emailTakenMapped() throws Exception {
    String email = newEmail();
    int threads = 2;
    CyclicBarrier start = new CyclicBarrier(threads);
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    List<Future<Result<UserAccountId>>> futures = new ArrayList<>();
    try {
      for (int i = 0; i < threads; i++) {
        futures.add(
            pool.submit(() -> {
              start.await(10, TimeUnit.SECONDS);
              return identityProvider.createUserAccount(
                  new CreateUserAccountRequest(
                      AccountType.SEEKER,
                      Role.JOB_SEEKER,
                      email,
                      newMobile(),
                      PASSWORD.toCharArray(),
                      Language.AR));
            }));
      }
      List<Result<UserAccountId>> results = new ArrayList<>();
      for (Future<Result<UserAccountId>> f : futures) {
        results.add(f.get(60, TimeUnit.SECONDS));
      }

      assertThat(results).filteredOn(Result::isSuccess).hasSize(1);
      assertThat(results)
          .filteredOn(Result::isFailure)
          .singleElement()
          .satisfies(r -> assertThat(r.error().code()).isEqualTo("IDENTITY_ACCESS_EMAIL_TAKEN"));
    } finally {
      pool.shutdownNow();
    }
    assertThat(count("SELECT count(*) FROM identity_access.user_account WHERE email = ?", email))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC01-I02 AC-BC01-02 a mobile taken in the database is reported as IDENTITY_ACCESS_MOBILE_TAKEN")
  void mobileTakenMapped() {
    String mobile = newMobile();
    jdbc.sql(INSERT_ACCOUNT)
        .param("id", UUID.randomUUID())
        .param("email", newEmail())
        .param("mobile", mobile)
        .param("status", "ACTIVE")
        .update();

    Result<UserAccountId> result =
        identityProvider.createUserAccount(
            new CreateUserAccountRequest(
                AccountType.SEEKER,
                Role.JOB_SEEKER,
                newEmail(),
                mobile,
                PASSWORD.toCharArray(),
                Language.AR));

    assertFailure(result, "IDENTITY_ACCESS_MOBILE_TAKEN");
  }

  @Test
  @DisplayName(
      "T-BC01-I03 AC-BC01-04 VerifyActivationCode commits the account update and the UserAccountActivated outbox row together; a failure after the outbox insert rolls back both")
  void activationAndOutboxInOneTransaction() {
    Login pending = givenPendingAccount(AccountType.EMPLOYER, Role.EMPLOYER_OWNER);
    String aggregateId = pending.id().value().toString();
    long highWater = outboxHighWater();
    jdbc.sql(
            "CREATE OR REPLACE FUNCTION identity_access.it_fail_outbox() RETURNS trigger AS $$"
                + " BEGIN IF NEW.aggregate_id = '"
                + aggregateId
                + "' THEN RAISE EXCEPTION 'forced outbox failure'; END IF; RETURN NEW; END $$"
                + " LANGUAGE plpgsql")
        .update();
    jdbc.sql(
            "CREATE TRIGGER it_fail_outbox AFTER INSERT ON identity_access.outbox"
                + " FOR EACH ROW EXECUTE FUNCTION identity_access.it_fail_outbox()")
        .update();
    try {
      Object outcome =
          catchThrowable(() -> {
            Result<Void> r =
                commandBus.send(new VerifyActivationCodeCommand(pending.mobile(), CODE));
            assertThat(r.isSuccess())
                .as("activation must not succeed while the outbox insert fails")
                .isFalse();
          });
      assertThat(outcome == null || !(outcome instanceof AssertionError))
          .as("forced failure: %s", outcome)
          .isTrue();

      assertThat(status(pending.id())).isEqualTo("PENDING_ACTIVATION");
      assertThat(outboxSince(highWater, "UserAccountActivated"))
          .noneMatch(r -> aggregateId.equals(r.get("aggregate_id")));
    } finally {
      jdbc.sql("DROP TRIGGER IF EXISTS it_fail_outbox ON identity_access.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS identity_access.it_fail_outbox()").update();
    }

    assertSuccess(commandBus.send(new VerifyActivationCodeCommand(pending.mobile(), CODE)));

    assertThat(status(pending.id())).isEqualTo("ACTIVE");
    List<Map<String, Object>> rows =
        outboxSince(highWater, "UserAccountActivated").stream()
            .filter(r -> aggregateId.equals(r.get("aggregate_id")))
            .toList();
    assertThat(rows)
        .singleElement()
        .satisfies(r -> {
          assertThat(r.get("aggregate_type")).isEqualTo("UserAccount");
          assertThat(((Number) r.get("event_version")).intValue()).isEqualTo(1);
          assertThat((String) r.get("payload"))
              .contains("\"accountType\"", "EMPLOYER", aggregateId)
              .doesNotContain(pending.email(), pending.mobile(), CODE);
        });
  }
}
