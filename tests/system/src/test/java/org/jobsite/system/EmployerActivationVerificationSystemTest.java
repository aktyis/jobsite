package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.jobsite.system.support.SystemTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * S5 — #45 {@code UserAccountActivated} from the real IAM to the real BC-05, and Saga_Catalog
 * EmployerVerification steps 1–4 (all in built modules): the owner's OTP activation in IAM
 * publishes #45, BC-05 activates the employer and publishes its own #20, its {@code
 * employer.OnEmployerActivated} subscription opens the verification request, the automatic check
 * worker (stub registry: UNAVAILABLE, TD D9) moves it to MANUAL_REVIEW with #21b, and the status
 * sync leaves the employer PENDING. Steps 5–11 need BC-14/BC-12/BC-15 (deferred).
 */
class EmployerActivationVerificationSystemTest extends SystemTest {

  private static final String EMP_45 = "employer.UserAccountActivatedHandler";
  private static final String JSP_45 = "job-seeker-profile.UserAccountActivatedHandler";
  private static final String EMP_20 = "employer.OnEmployerActivated";

  @Test
  @DisplayName(
      "T-SYS-40 T-SAGA-EmployerVerification-01/02 employer registers over REST, the owner activates by OTP: IAM #45(EMPLOYER) through the real relay+inbox makes BC-05 ACTIVE (BC-04 acknowledges #45 without effect), own #20 opens one AUTO_CHECK_PENDING request, the worker (stub registry) records MANUAL_REVIEW with one #21b reason REGISTRY_UNAVAILABLE and the employer is PENDING; a redelivered #20 opens no second request; all envelopes keep the activation's correlationId")
  void activationOpensVerification() throws Exception {
    // Given an employer registered over REST (BC-05 provisions the owner account in IAM)
    String companyId = "SY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    String mobile = nextMobile();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyName", "Acme " + companyId);
    body.put("email", companyId.toLowerCase(Locale.ROOT) + "@acme.test");
    body.put("mobile", mobile);
    body.put("companyId", companyId);
    body.put("registrationNumber", "R" + companyId);
    body.put("vatNumber", "V" + companyId);
    body.put("password", PASSWORD);
    body.put("preferredLanguage", "en");
    ResponseEntity<String> registered = postJson("/api/v1/employers", body, null);
    assertThat(registered.getStatusCode().value()).as(registered.getBody()).isEqualTo(201);
    UUID employerId = UUID.fromString(body(registered).path("employerId").asText());
    assertThat(employer(employerId, "status")).isEqualTo("PENDING_ACTIVATION");
    UUID owner =
        jdbc.sql(
                "SELECT user_account_id FROM employer.employer_membership"
                    + " WHERE employer_id = :e AND role = 'OWNER'")
            .param("e", employerId)
            .query(UUID.class)
            .single();

    // When the owner activates the account with the OTP (IAM publishes #45)
    UUID correlation = UUID.randomUUID();
    ResponseEntity<String> activated =
        sendJson(
            HttpMethod.POST,
            "/api/v1/account-activations",
            Map.of("mobile", mobile, "code", "123456"),
            null,
            correlation);
    assertThat(activated.getStatusCode().value()).as(activated.getBody()).isEqualTo(204);
    UUID activation =
        single(
            jdbc.sql(
                    "SELECT event_id FROM identity_access.outbox"
                        + " WHERE event_type = 'UserAccountActivated' AND aggregate_id = :a")
                .param("a", owner.toString())
                .query(UUID.class)
                .list());

    // Then BC-05 activates the employer; BC-04 acknowledges the EMPLOYER account without effect
    await(Duration.ofSeconds(20))
        .untilAsserted(() -> {
          assertThat(inboxStatus("employer", activation, EMP_45)).isEqualTo("PROCESSED");
          assertThat(inboxStatus("job_seeker_profile", activation, JSP_45)).isEqualTo("PROCESSED");
          assertThat(employer(employerId, "status")).isEqualTo("ACTIVE");
        });
    assertThat(
            count("SELECT count(*) FROM job_seeker_profile.job_seeker WHERE id = ?", owner))
        .isZero();
    UUID activatedEvent = single(outboxEvents(employerId, "EmployerActivated"));

    // And its own #20 opens the request; the worker moves it to MANUAL_REVIEW with #21b
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus("employer", activatedEvent, EMP_20)));
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> {
          assertThat(requestStates(employerId)).containsExactly("MANUAL_REVIEW");
          assertThat(outboxEvents(employerId, "EmployerVerificationFailed")).hasSize(1);
          assertThat(employer(employerId, "verification_status")).isEqualTo("PENDING");
        });
    Map<String, Object> failed =
        single(
            rows(
                "SELECT payload::text AS payload, aggregate_type FROM employer.outbox"
                    + " WHERE event_type = 'EmployerVerificationFailed' AND aggregate_id = ?",
                employerId.toString()));
    assertThat((String) failed.get("payload")).contains("REGISTRY_UNAVAILABLE");

    // The activation journey keeps its correlationId from IAM to #20
    for (UUID id : List.of(activation, activatedEvent)) {
      assertThat(correlationOf(id)).as("correlation of %s", id).isEqualTo(correlation);
    }

    // A redelivered #20 (same eventId) is deduped; no second request is opened
    jdbc.sql(
            "UPDATE employer.outbox SET status = 'PENDING', next_attempt_at = NULL,"
                + " published_at = NULL WHERE event_id = :e")
        .param("e", activatedEvent)
        .update();
    await(Duration.ofSeconds(20))
        .until(() ->
            "PUBLISHED"
                .equals(
                    jdbc.sql("SELECT status FROM employer.outbox WHERE event_id = :e")
                        .param("e", activatedEvent)
                        .query(String.class)
                        .single()));
    Awaitility.await()
        .during(Duration.ofSeconds(2))
        .atMost(Duration.ofSeconds(6))
        .until(() -> requestStates(employerId).size() == 1);
    assertThat(count("SELECT count(*) FROM employer.inbox WHERE event_id = ?", activatedEvent))
        .isOne();

    // The owner sees the pending verification through BC-05's API
    ResponseEntity<String> status =
        get(
            "/api/v1/employers/" + employerId + "/verification",
            owner + ";roles=EMPLOYER_OWNER");
    assertThat(status.getStatusCode().value()).as(status.getBody()).isEqualTo(200);
    assertThat(status.getBody()).contains("PENDING");
  }

  private String employer(UUID employerId, String column) {
    return jdbc.sql("SELECT " + column + " FROM employer.employer WHERE id = :e")
        .param("e", employerId)
        .query(String.class)
        .single();
  }

  private List<String> requestStates(UUID employerId) {
    return jdbc.sql("SELECT state FROM employer.verification_request WHERE employer_id = :e")
        .param("e", employerId)
        .query(String.class)
        .list();
  }

  private List<UUID> outboxEvents(UUID employerId, String type) {
    return jdbc.sql(
            "SELECT event_id FROM employer.outbox WHERE event_type = :t AND aggregate_id = :a")
        .param("t", type)
        .param("a", employerId.toString())
        .query(UUID.class)
        .list();
  }

  private UUID correlationOf(UUID eventId) {
    for (String schema : List.of("identity_access", "employer")) {
      List<UUID> c =
          jdbc.sql("SELECT correlation_id FROM " + schema + ".outbox WHERE event_id = :e")
              .param("e", eventId)
              .query(UUID.class)
              .list();
      if (!c.isEmpty()) {
        return c.get(0);
      }
    }
    return null;
  }

  private static <T> T single(List<T> list) {
    assertThat(list).hasSize(1);
    return list.get(0);
  }
}
