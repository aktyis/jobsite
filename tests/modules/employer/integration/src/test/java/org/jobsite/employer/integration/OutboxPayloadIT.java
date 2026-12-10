package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.application.command.SetLogoCommand;
import org.jobsite.employer.integration.support.EmployerIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S1 — serialised payloads of the published events in the outbox (I11, AC-33, NFR-39). */
class OutboxPayloadIT extends EmployerIntegrationTest {

  private static final UserAccountId OFFICER = new UserAccountId(UUID.randomUUID());
  private static final AdminId ADMIN = new AdminId(UUID.randomUUID());
  private static final List<String> PERSONAL =
      List.of("name", "companyName", "email", "mobile", "ownerUserAccountId");

  private void assertNoPersonalData(JsonNode payload) {
    for (String field : PERSONAL) {
      assertThat(payload.has(field)).as("payload field %s in %s", field, payload).isFalse();
    }
  }

  @Test
  @DisplayName(
      "T-BC05-I11 AC-BC05-33 #19, #49, #50, #51 (and the key sets of #20, #21a-d) in the outbox: typed IDs as UUID strings, #19 without ownerUserAccountId, no name/email/mobile, aggregate_id = employerId for all")
  void payloads() throws Exception {
    Registered rejected = registerManualReview(newCompanyId());
    assertSuccess(officer.reject(rejected.employerId(), OFFICER, "docs invalid"));
    Registered revoked = registerManualReview(newCompanyId());
    assertSuccess(officer.approve(revoked.employerId(), OFFICER));
    assertSuccess(adminCommands.revokeVerification(revoked.employerId(), OFFICER, "fraud"));
    assertSuccess(adminCommands.ban(revoked.employerId(), ADMIN, "spam"));
    assertSuccess(adminCommands.reinstate(revoked.employerId(), ADMIN));
    assertSuccess(
        commands.send(
            new SetLogoCommand(
                revoked.employerId(),
                "logo.png",
                "image/png",
                64,
                new ByteArrayInputStream(new byte[64]),
                revoked.ownerActor())));

    JsonNode registered = outboxPayload("EmployerRegistered", rejected.employerId());
    assertThat(registered.path("employerId").asText())
        .isEqualTo(rejected.employerId().value().toString());
    assertThat(registered.has("registeredAt")).isTrue();
    assertThat(registered.size()).isEqualTo(2);
    assertNoPersonalData(registered);

    JsonNode r49 = outboxPayload("EmployerVerificationRejected", rejected.employerId());
    assertThat(r49.path("employerId").asText()).isEqualTo(rejected.employerId().value().toString());
    assertThat(r49.path("reason").asText()).isEqualTo("docs invalid");
    assertThat(r49.has("rejectedAt")).isTrue();
    assertNoPersonalData(r49);

    JsonNode r50 = outboxPayload("EmployerVerificationRevoked", revoked.employerId());
    assertThat(r50.path("employerId").asText()).isEqualTo(revoked.employerId().value().toString());
    assertThat(r50.path("reason").asText()).isEqualTo("fraud");
    assertThat(r50.has("revokedAt")).isTrue();
    assertNoPersonalData(r50);

    JsonNode r51 = outboxPayload("EmployerReactivated", revoked.employerId());
    assertThat(r51.path("employerId").asText()).isEqualTo(revoked.employerId().value().toString());
    assertThat(r51.has("reactivatedAt")).isTrue();
    assertNoPersonalData(r51);

    for (String type :
        List.of(
            "EmployerRegistered",
            "EmployerActivated",
            "EmployerVerificationFailed",
            "EmployerVerificationRejected")) {
      assertThat(outboxCount(type, rejected.employerId())).as(type).isOne();
    }
    for (String type :
        List.of(
            "EmployerVerified",
            "EmployerVerificationRevoked",
            "EmployerDeactivated",
            "EmployerReactivated")) {
      assertThat(outboxCount(type, revoked.employerId())).as(type).isOne();
    }

    // AC-33 "all §8.1 payloads": exact key sets of the remaining events (test audit N-3).
    assertKeys(
        outboxPayload("EmployerActivated", rejected.employerId()), "employerId", "activatedAt");
    assertKeys(
        outboxPayload("EmployerVerificationFailed", rejected.employerId()), "employerId", "reason");
    assertKeys(
        outboxPayload("EmployerVerified", revoked.employerId()),
        "employerId",
        "method",
        "verifiedAt");
    assertThat(outboxPayload("EmployerVerified", revoked.employerId()).path("method").asText())
        .isEqualTo("MANUAL");
    assertKeys(outboxPayload("EmployerDeactivated", revoked.employerId()), "employerId", "reason");
    assertThat(outboxPayload("EmployerDeactivated", revoked.employerId()).path("reason").asText())
        .isEqualTo("spam");
    JsonNode r21c = outboxPayload("EmployerProfileUpdated", revoked.employerId());
    assertKeys(r21c, "employerId", "changedFields");
    assertThat(r21c.path("changedFields").toString()).isEqualTo("[\"logo\"]");
    assertKeys(r49, "employerId", "reason", "rejectedAt");
    assertKeys(r50, "employerId", "reason", "revokedAt");
    assertKeys(r51, "employerId", "reactivatedAt");
  }

  private static void assertKeys(JsonNode payload, String... keys) {
    List<String> names = new java.util.ArrayList<>();
    payload.fieldNames().forEachRemaining(names::add);
    assertThat(names).as("payload keys of %s", payload).containsExactlyInAnyOrder(keys);
  }
}
