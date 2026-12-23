package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jobsite.employer.integration.support.EmployerIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 (SAGA) — VerificationAutoCheckWorker on PostgreSQL with the production {@code
 * StubGovernmentRegistry}: claim committed before the call, no transaction during the call, lease
 * ({@code claimed_until}, Q-BC05-P03), {@code FOR UPDATE SKIP LOCKED}.
 */
class VerificationWorkerIT extends EmployerIntegrationTest {

  private Object requestColumn(Registered r, String column) {
    return jdbc.sql(
            "SELECT "
                + column
                + " FROM employer.verification_request WHERE employer_id = :e"
                + " ORDER BY opened_at DESC LIMIT 1")
        .param("e", r.employerId().value())
        .query()
        .optionalValue()
        .orElse(null);
  }

  @Test
  @DisplayName(
      "T-SAGA-EmployerVerification-02 AC-BC05-11 AC-BC05-34 AC-BC05-08 stub registry: the call runs with no transaction and an unlocked, already-claimed row; MANUAL_REVIEW with per-check results, #21b REGISTRY_UNAVAILABLE in the outbox, employer PENDING, lease cleared")
  void stubRegistryOutsideTransaction() throws Exception {
    Registered r = registerActive(newCompanyId());

    worker.runOnce();

    assertThat(registry.mobileCalls(r.companyId())).isOne();
    assertThat(registry.violations(r.companyId())).isEmpty();
    assertThat(requestState(r.employerId())).isEqualTo("MANUAL_REVIEW");
    assertThat(requestColumn(r, "check_registration_number")).isEqualTo("UNAVAILABLE");
    assertThat(requestColumn(r, "check_vat_number")).isEqualTo("UNAVAILABLE");
    assertThat(requestColumn(r, "check_mobile")).isEqualTo("UNAVAILABLE");
    assertThat(requestColumn(r, "checked_at")).isNotNull();
    assertThat(requestColumn(r, "claimed_until")).isNull();
    assertThat(outboxCount("EmployerVerificationFailed", r.employerId())).isOne();
    assertThat(outboxPayload("EmployerVerificationFailed", r.employerId()).path("reason").asText())
        .isEqualTo("REGISTRY_UNAVAILABLE");
    assertThat(employerColumn(r.employerId(), "verification_status")).isEqualTo("PENDING");
  }

  @Test
  @DisplayName(
      "T-BC05-A32 AC-BC05-34 Q-BC05-P03 a request claimed by a crashed worker (claimed_until in the future) is skipped until the 60 s lease expires, then checked once")
  void leaseHoldsUntilExpiry() {
    Registered r = registerActive(newCompanyId());
    jdbc.sql("UPDATE employer.verification_request SET claimed_until = :u WHERE employer_id = :e")
        .param("u", java.sql.Timestamp.from(clock.instant().plusSeconds(60)))
        .param("e", r.employerId().value())
        .update();

    worker.runOnce();
    assertThat(registry.mobileCalls(r.companyId())).isZero();
    assertThat(requestState(r.employerId())).isEqualTo("AUTO_CHECK_PENDING");

    clock.advance(Duration.ofSeconds(61));
    worker.runOnce();

    assertThat(registry.mobileCalls(r.companyId())).isOne();
    assertThat(requestState(r.employerId())).isEqualTo("MANUAL_REVIEW");
    assertThat(outboxCount("EmployerVerificationFailed", r.employerId())).isOne();
  }

  @Test
  @DisplayName(
      "AC-BC05-34 two workers at the same time: a request being checked by one is not claimed by the other (SKIP LOCKED + lease); one registry check, one #21b")
  void concurrentWorkersCheckOnce() throws Exception {
    Registered r = registerActive(newCompanyId());
    CountDownLatch entered = registry.hold(r.companyId());
    ExecutorService pool = Executors.newSingleThreadExecutor();
    try {
      Future<?> first = pool.submit(() -> worker.runOnce());
      assertThat(entered.await(30, TimeUnit.SECONDS))
          .as("first worker reached the registry")
          .isTrue();

      worker.runOnce();

      registry.release(r.companyId());
      first.get(60, TimeUnit.SECONDS);
    } finally {
      registry.release(r.companyId());
      pool.shutdownNow();
    }
    assertThat(registry.mobileCalls(r.companyId())).isOne();
    assertThat(requestState(r.employerId())).isEqualTo("MANUAL_REVIEW");
    assertThat(outboxCount("EmployerVerificationFailed", r.employerId())).isOne();
  }
}
