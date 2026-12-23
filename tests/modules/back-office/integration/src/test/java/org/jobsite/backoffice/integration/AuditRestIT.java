package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.lang.reflect.RecordComponent;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.backoffice.api.dto.AuditEntryResponse;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.api.VerificationOfficerCommands;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * The audit log on the wire: T-BC14-I03 (owner rejection audited, #38 in the outbox), T-BC14-I08
 * (no mutation endpoint), T-BC14-I09 (search on 10 000 rows) and the search filters (AC-BC14-10,
 * AC-BC14-12, AC-BC14-13 US-54).
 *
 * <p>Every test uses its own random administrator and target ids: the audit table is never emptied.
 */
class AuditRestIT extends BackOfficeIntegrationTest {

  private static String officer(UUID id) {
    return stubUser(id, "VERIFICATION_OFFICER", true);
  }

  private MockHttpServletResponse call(
      org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
      throws Exception {
    return mvc.perform(request).andReturn().getResponse();
  }

  // ------------------------------------------------------------------ I03

  @Test
  @DisplayName(
      "T-BC14-I03 AC-BC14-04 AC-BC14-28 INV-BC14-04 an owner that rejects the approval (409 EMPLOYER_VERIFICATION_INVALID_TRANSITION): the audit row REJECTED with the code and the outbox row of #38 are committed; the HTTP answer is the owner's code and status with the auditEntryId and the steps; the #38 payload carries no reason")
  void ownerRejectionIsAuditedAndPublished() throws Exception {
    UUID admin = UUID.randomUUID();
    UUID employer = UUID.randomUUID();
    owners.on(
        VerificationOfficerCommands.class,
        "approve",
        a ->
            Result.failure(
                Error.invalidState(
                    "EMPLOYER_VERIFICATION_INVALID_TRANSITION", "Not in manual review.")));

    MockHttpServletResponse response =
        call(
            post("/api/v1/admin/verification-queue/" + employer + "/approval")
                .header(STUB_HEADER, officer(admin)));

    assertProblem(response, 409, "EMPLOYER_VERIFICATION_INVALID_TRANSITION");
    JsonNode problem = body(response);
    String auditEntryId = problem.path("auditEntryId").asText();
    assertThat(auditEntryId).isNotBlank();
    assertThat(problem.path("steps")).hasSize(1);
    assertThat(problem.path("steps").get(0).path("outcome").asText()).isEqualTo("REJECTED");
    Map<String, Object> audit =
        row(
            "SELECT * FROM back_office.admin_audit_entry WHERE id = ?",
            UUID.fromString(auditEntryId));
    assertThat(audit.get("outcome")).isEqualTo("REJECTED");
    assertThat(audit.get("owner_error_code")).isEqualTo("EMPLOYER_VERIFICATION_INVALID_TRANSITION");
    assertThat(audit.get("admin_id")).isEqualTo(admin);
    assertThat(audit.get("action")).isEqualTo("APPROVE_EMPLOYER_VERIFICATION");
    assertThat(audit.get("target_id")).isEqualTo(employer.toString());
    assertThat(audit.get("source")).isEqualTo("ADMIN_COMMAND");
    assertThat(outboxCount("ModerationActionRecorded", auditEntryId)).isOne();
    JsonNode event = latestOutboxPayload("ModerationActionRecorded", auditEntryId);
    assertThat(event.path("outcome").asText()).isEqualTo("REJECTED");
    assertThat(event.path("adminId").asText()).isEqualTo(admin.toString());
    assertThat(event.path("reason").isNull() || event.path("reason").isMissingNode())
        .as("P3-BC14-PII")
        .isTrue();
  }

  @Test
  @DisplayName(
      "T-BC14-I03 AC-BC14-02 an accepted approval is 200 with AdminActionResponse {auditEntryId, outcome ACCEPTED, steps[{action, targetId, auditEntryId, outcome}]} and the row and outbox rows exist")
  void acceptedAnswerShape() throws Exception {
    UUID admin = UUID.randomUUID();
    UUID employer = UUID.randomUUID();

    MockHttpServletResponse response =
        call(
            post("/api/v1/admin/verification-queue/" + employer + "/approval")
                .header(STUB_HEADER, officer(admin)));

    assertThat(response.getStatus()).isEqualTo(200);
    JsonNode json = body(response);
    assertThat(json.path("outcome").asText()).isEqualTo("ACCEPTED");
    String auditEntryId = json.path("auditEntryId").asText();
    assertThat(json.path("steps")).hasSize(1);
    JsonNode step = json.path("steps").get(0);
    assertThat(step.path("action").asText()).isEqualTo("APPROVE_EMPLOYER_VERIFICATION");
    assertThat(step.path("targetId").asText()).isEqualTo(employer.toString());
    assertThat(step.path("auditEntryId").asText()).isEqualTo(auditEntryId);
    assertThat(step.path("outcome").asText()).isEqualTo("ACCEPTED");
    assertThat(
            row(
                "SELECT outcome FROM back_office.admin_audit_entry WHERE id = ?",
                UUID.fromString(auditEntryId)))
        .containsEntry("outcome", "ACCEPTED");
    assertThat(outboxCount("ModerationActionRecorded", auditEntryId)).isOne();
  }

  @Test
  @DisplayName(
      "T-BC14-I03 AC-BC14-06 AC-BC14-07 a follow-up step that fails is 200 with that step REJECTED in the steps (the owner change already happened): a ban whose second member cannot be disabled")
  void failedFollowUpStepIsStillOk() throws Exception {
    UUID admin = UUID.randomUUID();
    UUID employer = UUID.randomUUID();
    UUID member = UUID.randomUUID();
    owners.on(
        org.jobsite.employer.contracts.api.EmployerMembershipReader.class,
        "memberUserAccountIds",
        a -> List.of(new org.jobsite.buildingblocks.sharedkernel.UserAccountId(member)));
    owners.on(
        org.jobsite.identityaccess.contracts.api.IdentityProvider.class,
        "disableUserAccount",
        a ->
            Result.failure(Error.unavailable("IDENTITY_ACCESS_PROVIDER_UNAVAILABLE", "IAM down.")));

    MockHttpServletResponse response =
        call(
            post("/api/v1/admin/employers/" + employer + "/ban")
                .header(STUB_HEADER, admin(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"fraud\"}"));

    assertThat(response.getStatus()).isEqualTo(200);
    JsonNode steps = body(response).path("steps");
    assertThat(steps).hasSize(2);
    assertThat(steps.get(0).path("outcome").asText()).isEqualTo("ACCEPTED");
    assertThat(steps.get(1).path("outcome").asText()).isEqualTo("REJECTED");
    assertThat(steps.get(1).path("ownerErrorCode").asText())
        .isEqualTo("IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
    assertThat(auditRowsOf(admin)).isEqualTo(2);
  }

  // ------------------------------------------------------------------ I08

  @Test
  @DisplayName(
      "T-BC14-I08 AC-BC14-12 INV-BC14-02 PUT, PATCH and DELETE on the audit collection /api/v1/admin/audit-entries are 405 COMMON_METHOD_NOT_ALLOWED (a GET mapping exists there)")
  void collectionHasNoMutationMethods() throws Exception {
    UUID admin = UUID.randomUUID();

    for (var request :
        List.of(
            put("/api/v1/admin/audit-entries")
                .content("{}")
                .contentType(MediaType.APPLICATION_JSON),
            patch("/api/v1/admin/audit-entries")
                .content("{}")
                .contentType(MediaType.APPLICATION_JSON),
            delete("/api/v1/admin/audit-entries"))) {
      MockHttpServletResponse response = call(request.header(STUB_HEADER, admin(admin)));

      assertProblem(response, 405, "COMMON_METHOD_NOT_ALLOWED");
    }
  }

  @Test
  @DisplayName(
      "T-BC14-I08 AC-BC14-12 PUT and DELETE on /api/v1/admin/audit-entries/{id} never succeed (a client error) and the stored row is unchanged. Package 13.3 says 405, but section 12 maps no method on that path, so a router answers 404 there; the status is therefore not pinned beyond 4xx (package contradiction, recorded in the trace)")
  void itemPathHasNoMutationMethods() throws Exception {
    UUID admin = UUID.randomUUID();
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "INSERT INTO back_office.admin_audit_entry (id, admin_id, action, target_type, target_id,"
                + " reason, outcome, source, correlation_id, at) VALUES (?, ?, 'UNLOCK_ACCOUNT',"
                + " 'USER_ACCOUNT', ?, 'kept', 'ACCEPTED', 'ADMIN_COMMAND', ?, ?)")
        .param(1, id)
        .param(2, admin)
        .param(3, UUID.randomUUID().toString())
        .param(4, UUID.randomUUID())
        .param(5, Timestamp.from(clock.instant()))
        .update();

    MockHttpServletResponse put =
        call(
            put("/api/v1/admin/audit-entries/" + id)
                .header(STUB_HEADER, admin(admin))
                .content("{\"reason\":\"edited\"}")
                .contentType(MediaType.APPLICATION_JSON));
    MockHttpServletResponse del =
        call(delete("/api/v1/admin/audit-entries/" + id).header(STUB_HEADER, admin(admin)));

    assertThat(HttpStatusFamily.clientError(put.getStatus())).as("PUT " + put.getStatus()).isTrue();
    assertThat(HttpStatusFamily.clientError(del.getStatus()))
        .as("DELETE " + del.getStatus())
        .isTrue();
    assertThat(row("SELECT reason FROM back_office.admin_audit_entry WHERE id = ?", id))
        .containsEntry("reason", "kept");
  }

  private static final class HttpStatusFamily {
    static boolean clientError(int status) {
      return status >= 400 && status < 500;
    }
  }

  // ------------------------------------------------------------------ search

  private UUID insertAudit(
      UUID admin, String action, String targetType, String targetId, Instant at, String outcome) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "INSERT INTO back_office.admin_audit_entry (id, admin_id, action, target_type, target_id,"
                + " reason, outcome, source, correlation_id, at) VALUES (?, ?, ?, ?, ?, 'r', ?,"
                + " 'ADMIN_COMMAND', ?, ?)")
        .param(1, id)
        .param(2, admin)
        .param(3, action)
        .param(4, targetType)
        .param(5, targetId)
        .param(6, outcome)
        .param(7, UUID.randomUUID())
        .param(8, Timestamp.from(at))
        .update();
    return id;
  }

  @Test
  @DisplayName(
      "T-BC14-A17 AC-BC14-10 AC-BC14-13 GET /audit-entries filters by admin, action, target type, target id and the date range (both bounds inclusive), newest first, with the paging totals; the items carry id, adminId, action, targetType, targetId, reason, outcome, source, correlationId and at")
  void searchFiltersAndOrder() throws Exception {
    UUID viewer = UUID.randomUUID();
    UUID admin = UUID.randomUUID();
    String target = UUID.randomUUID().toString();
    Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
    UUID oldest = insertAudit(admin, "BAN_EMPLOYER", "EMPLOYER", target, t0, "ACCEPTED");
    UUID middle =
        insertAudit(admin, "BAN_EMPLOYER", "EMPLOYER", target, t0.plusSeconds(60), "REJECTED");
    UUID newest =
        insertAudit(
            admin, "UNLOCK_ACCOUNT", "USER_ACCOUNT", target, t0.plusSeconds(120), "ACCEPTED");
    insertAudit(UUID.randomUUID(), "BAN_EMPLOYER", "EMPLOYER", target, t0, "ACCEPTED");

    JsonNode byAdmin =
        body(
            call(
                get("/api/v1/admin/audit-entries")
                    .param("adminId", admin.toString())
                    .header(STUB_HEADER, admin(viewer))));
    JsonNode byAction =
        body(
            call(
                get("/api/v1/admin/audit-entries")
                    .param("adminId", admin.toString())
                    .param("action", "BAN_EMPLOYER")
                    .header(STUB_HEADER, admin(viewer))));
    JsonNode byType =
        body(
            call(
                get("/api/v1/admin/audit-entries")
                    .param("targetType", "USER_ACCOUNT")
                    .param("targetId", target)
                    .header(STUB_HEADER, admin(viewer))));
    JsonNode byRange =
        body(
            call(
                get("/api/v1/admin/audit-entries")
                    .param("adminId", admin.toString())
                    .param("from", t0.plusSeconds(60).toString())
                    .param("to", t0.plusSeconds(120).toString())
                    .header(STUB_HEADER, admin(viewer))));
    JsonNode secondPage =
        body(
            call(
                get("/api/v1/admin/audit-entries")
                    .param("adminId", admin.toString())
                    .param("page", "1")
                    .param("size", "2")
                    .header(STUB_HEADER, admin(viewer))));

    assertThat(ids(byAdmin))
        .containsExactly(newest.toString(), middle.toString(), oldest.toString());
    assertThat(byAdmin.path("totalItems").asInt()).isEqualTo(3);
    assertThat(ids(byAction)).containsExactly(middle.toString(), oldest.toString());
    assertThat(ids(byType)).containsExactly(newest.toString());
    assertThat(ids(byRange))
        .as("from and to are inclusive")
        .containsExactly(newest.toString(), middle.toString());
    assertThat(ids(secondPage)).containsExactly(oldest.toString());
    assertThat(secondPage.path("totalItems").asInt()).isEqualTo(3);
    JsonNode item = byAdmin.path("items").get(0);
    assertThat(item.path("adminId").asText()).isEqualTo(admin.toString());
    assertThat(item.path("action").asText()).isEqualTo("UNLOCK_ACCOUNT");
    assertThat(item.path("targetType").asText()).isEqualTo("USER_ACCOUNT");
    assertThat(item.path("targetId").asText()).isEqualTo(target);
    assertThat(item.path("reason").asText()).isEqualTo("r");
    assertThat(item.path("outcome").asText()).isEqualTo("ACCEPTED");
    assertThat(item.path("source").asText()).isEqualTo("ADMIN_COMMAND");
    assertThat(item.path("correlationId").asText()).isNotBlank();
    assertThat(Instant.parse(item.path("at").asText())).isEqualTo(t0.plusSeconds(120));
  }

  private static List<String> ids(JsonNode page) {
    return java.util.stream.StreamSupport.stream(page.path("items").spliterator(), false)
        .map(n -> n.path("id").asText())
        .toList();
  }

  @Test
  @DisplayName(
      "T-BC14-A17 AC-BC14-10 from after to is 400 BACK_OFFICE_INVALID_DATE_RANGE; page -1 and size 101 are 400 BACK_OFFICE_INVALID_PAGE")
  void searchValidation() throws Exception {
    UUID viewer = UUID.randomUUID();

    assertProblem(
        call(
            get("/api/v1/admin/audit-entries")
                .param("from", "2026-12-02T00:00:00Z")
                .param("to", "2026-12-01T00:00:00Z")
                .header(STUB_HEADER, admin(viewer))),
        400,
        "BACK_OFFICE_INVALID_DATE_RANGE");
    assertProblem(
        call(
            get("/api/v1/admin/audit-entries")
                .param("page", "-1")
                .header(STUB_HEADER, admin(viewer))),
        400,
        "BACK_OFFICE_INVALID_PAGE");
    assertProblem(
        call(
            get("/api/v1/admin/audit-entries")
                .param("size", "101")
                .header(STUB_HEADER, admin(viewer))),
        400,
        "BACK_OFFICE_INVALID_PAGE");
  }

  @Test
  @DisplayName(
      "T-BC14-A17 P3-BC14-PII the audit response DTO has no component named email, mobile, phone, firstName or lastName")
  void auditResponseHasNoPersonalData() {
    List<String> names =
        Arrays.stream(AuditEntryResponse.class.getRecordComponents())
            .map(RecordComponent::getName)
            .toList();

    assertThat(names)
        .isNotEmpty()
        .noneMatch(n -> n.matches("(?i).*(email|mobile|phone|firstname|lastname).*"));
  }

  // ------------------------------------------------------------------ I09

  @Test
  @DisplayName(
      "T-BC14-I09 US-54 a search by administrator and date range over 10 000 audit rows of that administrator answers in under 500 ms (after one warm-up call) and the planner uses ix_audit_admin_at")
  void searchOnTenThousandRowsUsesTheIndex() throws Exception {
    UUID viewer = UUID.randomUUID();
    UUID admin = UUID.randomUUID();
    Instant start = Instant.parse("2026-06-01T00:00:00Z");
    jdbc.sql(
            "INSERT INTO back_office.admin_audit_entry (id, admin_id, action, target_type, target_id,"
                + " outcome, source, correlation_id, at) SELECT gen_random_uuid(), ?,"
                + " 'UNLOCK_ACCOUNT', 'USER_ACCOUNT', 'bulk-' || g, 'ACCEPTED', 'ADMIN_COMMAND',"
                + " gen_random_uuid(), ?::timestamptz + (g || ' minutes')::interval FROM"
                + " generate_series(1, 10000) g")
        .param(1, admin)
        .param(2, Timestamp.from(start))
        .update();
    jdbc.sql("ANALYZE back_office.admin_audit_entry").update();
    var request =
        get("/api/v1/admin/audit-entries")
            .param("adminId", admin.toString())
            .param("from", start.plus(Duration.ofDays(1)).toString())
            .param("to", start.plus(Duration.ofDays(3)).toString())
            .param("size", "50")
            .header(STUB_HEADER, admin(viewer));
    assertThat(call(request).getStatus()).isEqualTo(200);

    long began = System.nanoTime();
    MockHttpServletResponse response = call(request);
    long millis = Duration.ofNanos(System.nanoTime() - began).toMillis();

    assertThat(response.getStatus()).isEqualTo(200);
    assertThat(body(response).path("totalItems").asInt()).isEqualTo(2 * 24 * 60 + 1);
    assertThat(millis).as("search time in ms").isLessThan(500);
    List<String> plan =
        jdbc.sql(
                "EXPLAIN SELECT * FROM back_office.admin_audit_entry WHERE admin_id = ? AND at >= ?"
                    + " AND at <= ? ORDER BY at DESC LIMIT 50")
            .param(1, admin)
            .param(2, Timestamp.from(start.plus(Duration.ofDays(1))))
            .param(3, Timestamp.from(start.plus(Duration.ofDays(3))))
            .query(String.class)
            .list();
    assertThat(String.join("\n", plan)).contains("ix_audit_admin_at");
  }
}
