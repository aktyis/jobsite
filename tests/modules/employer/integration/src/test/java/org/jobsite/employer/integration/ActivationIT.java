package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import org.awaitility.Awaitility;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.employer.integration.support.EmployerIntegrationTest;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S2 — #45 through the kernel inbox, outbox in the same transaction (package §14.1). */
class ActivationIT extends EmployerIntegrationTest {

  private Map<String, Object> inboxRow(EventEnvelope<?> envelope) {
    return jdbc
        .sql(
            "SELECT status, attempts FROM employer.inbox WHERE event_id = :e AND handler_name = :h")
        .param("e", envelope.eventId())
        .param("h", ACTIVATION_HANDLER)
        .query()
        .listOfRows()
        .stream()
        .findFirst()
        .orElse(Map.of());
  }

  @Test
  @DisplayName(
      "T-BC05-I05 AC-BC05-06 ActivateEmployerAccount commits the employer row and outbox #20 (aggregateType Employer) together; a forced rollback leaves neither (then the inbox retry succeeds)")
  void activationAndOutboxInOneTransaction() {
    Registered r = register(newCompanyId());
    Runnable drop = failOutboxInsert("EmployerActivated", r.employerId());
    EventEnvelope<UserAccountActivated> envelope = activation(r.owner());
    try {
      deliver(envelope);

      await(Duration.ofSeconds(20))
          .until(() -> {
            Map<String, Object> row = inboxRow(envelope);
            return !row.isEmpty() && ((Number) row.get("attempts")).intValue() >= 1;
          });
      assertThat(inboxRow(envelope).get("status")).isNotEqualTo("PROCESSED");
      assertThat(employerColumn(r.employerId(), "status")).isEqualTo("PENDING_ACTIVATION");
      assertThat(outboxCount("EmployerActivated", r.employerId())).isZero();
    } finally {
      drop.run();
    }
    // The kernel inbox schedules the retry on the injected (frozen) MutableClock: 1 s backoff.
    clock.advance(Duration.ofMinutes(1));

    await(Duration.ofSeconds(30)).until(() -> "PROCESSED".equals(inboxRow(envelope).get("status")));
    assertThat(employerColumn(r.employerId(), "status")).isEqualTo("ACTIVE");
    assertThat(employerColumn(r.employerId(), "verification_status")).isEqualTo("PENDING");
    assertThat(outboxCount("EmployerActivated", r.employerId())).isOne();
    assertThat(
            jdbc.sql(
                    "SELECT aggregate_type FROM employer.outbox WHERE event_type = 'EmployerActivated'"
                        + " AND aggregate_id = :a")
                .param("a", r.employerId().value().toString())
                .query(String.class)
                .single())
        .isEqualTo("Employer");
  }

  @Test
  @DisplayName(
      "T-BC05-I06 AC-BC05-06 AC-BC05-07 the same #45 eventId delivered twice: one inbox row, one #20, and (own #20 through the inbox) exactly one verification request")
  void duplicateDeliveryDeduplicated() {
    Registered r = register(newCompanyId());
    EventEnvelope<UserAccountActivated> envelope = activation(r.owner());

    deliver(envelope);
    deliver(envelope);

    await(Duration.ofSeconds(20)).until(() -> "PROCESSED".equals(inboxRow(envelope).get("status")));
    await(Duration.ofSeconds(20)).until(() -> requestState(r.employerId()) != null);
    Awaitility.await()
        .during(Duration.ofMillis(1500))
        .atMost(Duration.ofSeconds(5))
        .until(() -> outboxCount("EmployerActivated", r.employerId()) == 1);
    assertThat(count("SELECT count(*) FROM employer.inbox WHERE event_id = ?", envelope.eventId()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM employer.verification_request WHERE employer_id = ?",
                r.employerId().value()))
        .isOne();
    assertThat(requestState(r.employerId())).isEqualTo("AUTO_CHECK_PENDING");
  }
}
