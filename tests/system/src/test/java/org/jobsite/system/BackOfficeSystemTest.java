package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.backoffice.application.subscriber.OnEmployerVerificationFailed;
import org.jobsite.backoffice.application.subscriber.OnPartnerOnboarded;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.system.support.JobPostingFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * Wave 7: BC-14 back-office running for real in the host. Staff act over REST with the real
 * security filter chain (stub authentication, profile {@code it}); the owner modules (BC-05, BC-07,
 * BC-08, BC-01, BC-04) answer through their real contract facades; #21b, #34, #28, #38 and #39
 * travel through the real relay and inbox. Every journey creates its own employer, posting, partner
 * or seeker and asserts only on its own ids (no accumulating counts).
 */
class BackOfficeSystemTest extends JobPostingFixtures {

  private static final String ADMIN = "/api/v1/admin";

  // ---------------------------------------------------------------- verification queue

  @Test
  @DisplayName(
      "T-SYS-93 BC-05 -> BC-14 -> BC-05 the real #21b of a freshly activated employer is consumed by BC-14 (inbox PROCESSED, one PENDING queue entry, open case readable by an officer); the officer approves over REST: BC-05 becomes VERIFIED, the audit log has one ACCEPTED APPROVE_EMPLOYER_VERIFICATION entry, #38 carries a null reason, and the real #21a removes the queue entry")
  void verificationQueueFollowsBc05() throws Exception {
    Employer acme = givenActiveEmployer();
    UUID employerId = acme.employerId();
    UUID failed = awaitEmployerEvent(employerId, "EmployerVerificationFailed");
    await(Duration.ofSeconds(20))
        .untilAsserted(() -> {
          assertThat(inboxStatus("back_office", failed, OnEmployerVerificationFailed.NAME))
              .isEqualTo("PROCESSED");
          assertThat(queueState(employerId)).isEqualTo("PENDING");
        });

    String officer = officerHeader();
    ResponseEntity<String> open = get(ADMIN + "/verification-queue/" + employerId, officer);
    assertThat(open.getStatusCode().value()).as(open.getBody()).isEqualTo(200);

    ResponseEntity<String> approved =
        postJson(ADMIN + "/verification-queue/" + employerId + "/approval", null, officer);
    assertThat(approved.getStatusCode().value()).as(approved.getBody()).isEqualTo(200);
    assertThat(body(approved).path("outcome").asText()).isEqualTo("ACCEPTED");
    UUID auditId = UUID.fromString(body(approved).path("auditEntryId").asText());

    assertThat(
            jdbc.sql("SELECT verification_status FROM employer.employer WHERE id = :e")
                .param("e", employerId)
                .query(String.class)
                .single())
        .isEqualTo("VERIFIED");
    List<JsonNode> entries = auditOf(employerId.toString(), "APPROVE_EMPLOYER_VERIFICATION");
    assertThat(entries).hasSize(1);
    assertThat(entries.get(0).path("outcome").asText()).isEqualTo("ACCEPTED");
    assertThat(entries.get(0).path("id").asText()).isEqualTo(auditId.toString());
    assertRecordedEventHasNullReason(auditId);

    // the real #21a empties the queue entry
    await(Duration.ofSeconds(20)).until(() -> queueState(employerId) == null);
  }

  // ---------------------------------------------------------------- partner onboarded

  @Test
  @DisplayName(
      "T-SYS-94 BC-08 -> BC-14 a partner registers over REST; the admin recommends and approves it through BC-14 (two audited steps, BC-08 accepts); the real #34 reaches the real BC-14 consumer (inbox PROCESSED) and the partner shows in GET /admin/partners with its organization name; a redelivered #34 leaves one read-model row")
  void onboardedPartnerReachesReadModel() throws Exception {
    String tag = UUID.randomUUID().toString().substring(0, 8);
    String partnerStub = UUID.randomUUID() + ";roles=PARTNER;mfa=false";
    ResponseEntity<String> registered =
        postJson(
            "/api/v1/partners",
            Map.of(
                "organizationName", "BO Jobs " + tag,
                "website", "https://bo-" + tag + ".example.ps",
                "contactName", "Rami Khalil",
                "contactEmail", "rami-" + tag + "@bo.example.ps",
                "contactPhone", "+970599123456"),
            partnerStub);
    assertThat(registered.getStatusCode().value()).as(registered.getBody()).isEqualTo(201);
    UUID partnerId = UUID.fromString(body(registered).path("partnerId").asText());

    String admin = adminHeader();
    ResponseEntity<String> recommended =
        postJson(
            ADMIN + "/partners/" + partnerId + "/recommendation",
            Map.of("recommended", true),
            admin);
    assertThat(recommended.getStatusCode().value()).as(recommended.getBody()).isEqualTo(200);
    ResponseEntity<String> approved =
        postJson(ADMIN + "/partners/" + partnerId + "/approval", null, admin);
    assertThat(approved.getStatusCode().value()).as(approved.getBody()).isEqualTo(200);
    assertThat(body(approved).path("outcome").asText()).isEqualTo("ACCEPTED");
    assertThat(auditOf(partnerId.toString(), "SET_PARTNER_RECOMMENDED")).hasSize(1);
    assertThat(auditOf(partnerId.toString(), "APPROVE_PARTNER")).hasSize(1);

    UUID onboarded = single(outboxEvents("partner_integration", "PartnerOnboarded", partnerId));
    await(Duration.ofSeconds(20))
        .untilAsserted(() -> {
          assertThat(inboxStatus("back_office", onboarded, OnPartnerOnboarded.NAME))
              .isEqualTo("PROCESSED");
          assertThat(
                  count(
                      "SELECT count(*) FROM back_office.onboarded_partner WHERE partner_id = ?",
                      partnerId))
              .isOne();
        });
    assertThat(
            jdbc.sql(
                    "SELECT organization_name FROM back_office.onboarded_partner"
                        + " WHERE partner_id = :p")
                .param("p", partnerId)
                .query(String.class)
                .single())
        .isEqualTo("BO Jobs " + tag);
    JsonNode listed = body(get(ADMIN + "/partners?size=100", admin));
    boolean visible = false;
    for (JsonNode p : listed.path("items")) {
      visible |= partnerId.toString().equals(p.path("partnerId").asText());
    }
    // the list is paged by onboarding time, newest first: a fresh partner is on the first page
    assertThat(visible).as("partner %s on the first page", partnerId).isTrue();

    // a redelivered #34 (same eventId) is deduped by the inbox and leaves one row
    jdbc.sql(
            "UPDATE partner_integration.outbox SET status = 'PENDING', next_attempt_at = NULL,"
                + " published_at = NULL WHERE event_id = :e")
        .param("e", onboarded)
        .update();
    await(Duration.ofSeconds(20))
        .until(() ->
            jdbc.sql(
                        "SELECT count(*) FROM partner_integration.outbox WHERE event_id = :e"
                            + " AND status = 'PUBLISHED' AND published_at IS NOT NULL")
                    .param("e", onboarded)
                    .query(Long.class)
                    .single()
                == 1);
    // the second delivery has reached the inbox: still one inbox row, PROCESSED, one read-model row
    org.awaitility.Awaitility.await()
        .during(Duration.ofSeconds(1))
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          assertThat(
                  count(
                      "SELECT count(*) FROM back_office.inbox WHERE event_id = ? AND handler_name = ?",
                      onboarded,
                      OnPartnerOnboarded.NAME))
              .isOne();
          assertThat(inboxStatus("back_office", onboarded, OnPartnerOnboarded.NAME))
              .isEqualTo("PROCESSED");
          assertThat(
                  count(
                      "SELECT count(*) FROM back_office.onboarded_partner WHERE partner_id = ?",
                      partnerId))
              .isOne();
        });
  }

  // ---------------------------------------------------------------- moderation

  @Test
  @DisplayName(
      "T-SYS-95 BC-14 -> BC-07 an admin suspends an ACTIVE posting over REST with a reason code and a free-text note: 201, the posting is SUSPENDED, BC-07's #28 carries the closed reason code, the audit entry keeps the note, and BC-14's #38 carries reason=null with no trace of the note in any back_office outbox payload; a second suspend is refused by BC-07 and audited REJECTED; REINSTATE reactivates the posting")
  void moderationSuspendsAndReinstates() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID posting =
        givenActivePosting(acme, postingBody(codes, "Moderated Engineer", codes.skillA()));
    String note = "Confidential-note-" + UUID.randomUUID();
    String admin = adminHeader();

    ResponseEntity<String> suspended =
        postJson(
            ADMIN + "/moderation-cases",
            Map.of(
                "jobPostingId",
                posting,
                "decision",
                "SUSPEND",
                "reasonCode",
                "MISLEADING_OR_FRAUDULENT",
                "reason",
                note),
            admin);
    assertThat(suspended.getStatusCode().value()).as(suspended.getBody()).isEqualTo(201);
    assertThat(suspended.getHeaders().getLocation()).isNotNull();
    UUID auditId = UUID.fromString(body(suspended).path("auditEntryId").asText());
    assertThat(postingStatus(posting)).isEqualTo("SUSPENDED");

    UUID jobSuspended = single(outboxEvents("job_posting", "JobSuspended", posting));
    String payload =
        jdbc.sql("SELECT payload::text FROM job_posting.outbox WHERE event_id = :e")
            .param("e", jobSuspended)
            .query(String.class)
            .single();
    assertThat(payload).contains("MISLEADING_OR_FRAUDULENT").doesNotContain(note);

    List<JsonNode> entries = auditOf(posting.toString(), "SUSPEND_JOB_POSTING");
    assertThat(entries).hasSize(1);
    assertThat(entries.get(0).path("outcome").asText()).isEqualTo("ACCEPTED");
    assertThat(entries.get(0).path("reason").asText()).isEqualTo(note);
    assertRecordedEventHasNullReason(auditId);
    assertThat(
            count(
                "SELECT count(*) FROM back_office.outbox WHERE payload::text LIKE ?",
                "%" + note + "%"))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM back_office.moderation_case WHERE job_posting_id = ?",
                posting))
        .isOne();

    // a second suspend: BC-07 refuses, BC-14 audits REJECTED with the owner's code
    ResponseEntity<String> again =
        postJson(
            ADMIN + "/moderation-cases",
            Map.of(
                "jobPostingId", posting,
                "decision", "SUSPEND",
                "reasonCode", "POLICY_VIOLATION",
                "reason", "again"),
            admin);
    assertThat(again.getStatusCode().value()).as(again.getBody()).isEqualTo(409);
    List<JsonNode> all = auditOf(posting.toString(), "SUSPEND_JOB_POSTING");
    assertThat(all).hasSize(2);
    assertThat(all.stream().map(n -> n.path("outcome").asText()))
        .containsExactlyInAnyOrder("ACCEPTED", "REJECTED");
    assertThat(postingStatus(posting)).isEqualTo("SUSPENDED");

    ResponseEntity<String> reinstated =
        postJson(
            ADMIN + "/moderation-cases",
            Map.of("jobPostingId", posting, "decision", "REINSTATE", "reason", "checked"),
            admin);
    assertThat(reinstated.getStatusCode().value()).as(reinstated.getBody()).isEqualTo(201);
    assertThat(postingStatus(posting)).isEqualTo("ACTIVE");
    assertThat(auditOf(posting.toString(), "REINSTATE_JOB_POSTING")).hasSize(1);
  }

  // ---------------------------------------------------------------- employer ban chain

  @Test
  @DisplayName(
      "T-SYS-96 BC-14 -> BC-05 -> BC-01 an admin bans an ACTIVE employer that has an owner and a recruiter: BC-05 is BANNED, BC-14 disables both member accounts in IAM (the owner can no longer log in), the audit log has one BAN_EMPLOYER and two DISABLE_USER_ACCOUNT entries (ACCEPTED), a second ban is refused by BC-05 and audited REJECTED; reinstatement re-enables both accounts")
  void banEmployerDisablesMembers() throws Exception {
    Employer acme = givenActiveEmployer();
    UUID employerId = acme.employerId();
    Login recruiter = givenActiveRecruiterAccount();
    ResponseEntity<String> added =
        postJson(
            "/api/v1/employers/" + employerId + "/members",
            Map.of("userAccountId", recruiter.id().value(), "role", "RECRUITER"),
            acme.stub());
    assertThat(added.getStatusCode().value()).as(added.getBody()).isEqualTo(201);
    String admin = adminHeader();

    ResponseEntity<String> banned =
        postJson(
            ADMIN + "/employers/" + employerId + "/ban", Map.of("reason", "fraud ring"), admin);
    assertThat(banned.getStatusCode().value()).as(banned.getBody()).isEqualTo(200);
    assertThat(employerStatus(employerId)).isEqualTo("BANNED");
    assertThat(body(banned).path("steps")).hasSize(3);
    for (JsonNode step : body(banned).path("steps")) {
      assertThat(step.path("outcome").asText()).as(step.toString()).isEqualTo("ACCEPTED");
    }
    assertThat(accountStatusOf(acme.owner())).isEqualTo("DISABLED");
    assertThat(accountStatusOf(recruiter.id().value())).isEqualTo("DISABLED");

    assertThat(auditOf(employerId.toString(), "BAN_EMPLOYER")).hasSize(1);
    for (UUID member : List.of(acme.owner(), recruiter.id().value())) {
      List<JsonNode> disabled = auditOf(member.toString(), "DISABLE_USER_ACCOUNT");
      assertThat(disabled).hasSize(1);
      assertThat(disabled.get(0).path("outcome").asText()).isEqualTo("ACCEPTED");
    }
    ResponseEntity<String> login = logIn(recruiter.email(), PASSWORD);
    assertThat(login.getStatusCode().value()).as(login.getBody()).isEqualTo(403);

    // a second ban: BC-05 refuses, nothing else changes, the refusal is audited
    ResponseEntity<String> twice =
        postJson(ADMIN + "/employers/" + employerId + "/ban", Map.of("reason", "again"), admin);
    assertThat(twice.getStatusCode().value()).as(twice.getBody()).isEqualTo(409);
    List<JsonNode> bans = auditOf(employerId.toString(), "BAN_EMPLOYER");
    assertThat(bans).hasSize(2);
    assertThat(bans.stream().map(n -> n.path("outcome").asText()))
        .containsExactlyInAnyOrder("ACCEPTED", "REJECTED");

    ResponseEntity<String> reinstated =
        postJson(ADMIN + "/employers/" + employerId + "/reinstatement", null, admin);
    assertThat(reinstated.getStatusCode().value()).as(reinstated.getBody()).isEqualTo(200);
    assertThat(employerStatus(employerId)).isEqualTo("ACTIVE");
    assertThat(accountStatusOf(acme.owner())).isEqualTo("ACTIVE");
    assertThat(accountStatusOf(recruiter.id().value())).isEqualTo("ACTIVE");
    assertThat(auditOf(employerId.toString(), "REINSTATE_EMPLOYER")).hasSize(1);
  }

  // ---------------------------------------------------------------- system setting

  @Test
  @DisplayName(
      "T-SYS-97 BC-14 an admin changes identity-access.access-log-retention-days over REST: 200, the setting row and its change history hold the new value, the audit entry has before and after, #39 and #38 are published in one correlation (#38 reason null), IAM's inbox processes #39 and its security_setting follows; a value outside the allowed range is refused 4xx with no audit entry, no #39 and an unchanged value; the original value is restored")
  void settingChangeIsAuditedAndPublished() throws Exception {
    String key = "identity-access.access-log-retention-days";
    String admin = adminHeader();
    String original = settingValue(key);
    // direction away from the 3650 upper bound of the range, so the new value is always valid
    String changed =
        String.valueOf(Integer.parseInt(original) + (Integer.parseInt(original) >= 3650 ? -1 : 1));
    UUID correlation = UUID.randomUUID();
    boolean passed = false;
    try {
      ResponseEntity<String> put =
          sendJson(
              HttpMethod.PUT,
              ADMIN + "/system-settings/" + key,
              Map.of("value", changed, "reason", "system test"),
              admin,
              correlation);
      assertThat(put.getStatusCode().value()).as(put.getBody()).isEqualTo(200);
      UUID auditId = UUID.fromString(body(put).path("auditEntryId").asText());
      assertThat(settingValue(key)).isEqualTo(changed);
      assertThat(
              count(
                  "SELECT count(*) FROM back_office.system_setting_change"
                      + " WHERE setting_key = ? AND new_value = ?",
                  key,
                  changed))
          .isOne();

      List<JsonNode> entries = auditOf(key, "UPDATE_SYSTEM_SETTING");
      JsonNode entry =
          entries.stream()
              .filter(n -> auditId.toString().equals(n.path("id").asText()))
              .findFirst()
              .orElseThrow();
      assertThat(entry.path("before").asText()).contains(original);
      assertThat(entry.path("after").asText()).contains(changed);

      UUID changedEvent =
          jdbc.sql(
                  "SELECT event_id FROM back_office.outbox WHERE correlation_id = :c"
                      + " AND event_type = 'SystemSettingChanged'")
              .param("c", correlation)
              .query(UUID.class)
              .single();
      assertRecordedEventHasNullReason(auditId);
      assertThat(
              count(
                  "SELECT count(*) FROM back_office.outbox WHERE correlation_id = ?"
                      + " AND event_type = 'ModerationActionRecorded'",
                  correlation))
          .isOne();
      await(Duration.ofSeconds(20))
          .until(() ->
              "PROCESSED"
                  .equals(
                      inboxStatus(
                          "identity_access",
                          changedEvent,
                          "identity-access.SystemSettingChangedSubscriber")));
      assertThat(
              jdbc.sql(
                      "SELECT setting_value FROM identity_access.security_setting"
                          + " WHERE setting_key = :k")
                  .param("k", key)
                  .query(String.class)
                  .single())
          .isEqualTo(changed);

      // out of range: refused, nothing written, nothing published
      long auditBefore = auditCount(key);
      long eventsBefore =
          count(
              "SELECT count(*) FROM back_office.outbox WHERE event_type = 'SystemSettingChanged'"
                  + " AND payload::text LIKE ?",
              "%" + key + "%");
      ResponseEntity<String> bad =
          putJson(ADMIN + "/system-settings/" + key, Map.of("value", "1", "reason", "x"), admin);
      assertThat(bad.getStatusCode().value()).as(bad.getBody()).isEqualTo(400);
      assertThat(settingValue(key)).isEqualTo(changed);
      assertThat(auditCount(key)).isEqualTo(auditBefore);
      assertThat(
              count(
                  "SELECT count(*) FROM back_office.outbox WHERE event_type = 'SystemSettingChanged'"
                      + " AND payload::text LIKE ?",
                  "%" + key + "%"))
          .isEqualTo(eventsBefore);
      passed = true;
    } finally {
      // always restore the global setting; a failed restore only fails the test when nothing else
      // did
      ResponseEntity<String> restored =
          putJson(
              ADMIN + "/system-settings/" + key,
              Map.of("value", original, "reason", "restore"),
              admin);
      if (passed) {
        assertThat(restored.getStatusCode().value()).as(restored.getBody()).isEqualTo(200);
        assertThat(settingValue(key)).isEqualTo(original);
      }
    }
  }

  // ---------------------------------------------------------------- staff-only security

  @Test
  @DisplayName(
      "T-SYS-98 real filter chain: every BC-14 route family refuses an anonymous caller (401) and non-staff roles JOB_SEEKER, EMPLOYER_OWNER and PARTNER (403); an ADMIN without verified MFA is refused (401/403) and leaves no audit entry; a VERIFICATION_OFFICER may use the verification queue but not admin-only routes; a MATCHING_POLICY_OWNER may read the matching policy but not the settings")
  void staffOnlySecurity() throws Exception {
    UUID someId = UUID.randomUUID();
    String seeker = UUID.randomUUID() + ";roles=JOB_SEEKER";
    String owner = UUID.randomUUID() + ";roles=EMPLOYER_OWNER;mfa=false";
    String partner = UUID.randomUUID() + ";roles=PARTNER;mfa=false";
    String adminNoMfa = UUID.randomUUID() + ";roles=ADMIN;mfa=false";
    List<String[]> routes =
        List.of(
            new String[] {"GET", "/verification-queue"},
            new String[] {"POST", "/verification-queue/" + someId + "/approval"},
            new String[] {"GET", "/job-postings"},
            new String[] {"POST", "/moderation-cases"},
            new String[] {"GET", "/system-settings"},
            new String[] {"PUT", "/system-settings/identity-access.access-log-retention-days"},
            new String[] {"GET", "/audit-entries"},
            new String[] {"GET", "/partners"},
            new String[] {"POST", "/employers/" + someId + "/ban"},
            new String[] {"GET", "/matching-policy"},
            new String[] {
              "GET", "/reports/REGISTRATIONS?from=2026-01-01T00:00:00Z&to=2026-01-02T00:00:00Z"
            });
    long auditBefore =
        count(
            "SELECT count(*) FROM back_office.admin_audit_entry WHERE target_id = ?",
            someId.toString());
    for (String[] route : routes) {
      String path = ADMIN + route[1];
      HttpMethod method = HttpMethod.valueOf(route[0]);
      assertThat(status(method, path, null)).as("%s %s anonymous", route[0], path).isEqualTo(401);
      for (String who : List.of(seeker, owner, partner)) {
        assertThat(status(method, path, who))
            .as("%s %s as %s", route[0], path, who.substring(37))
            .isEqualTo(403);
      }
      int noMfa = status(method, path, adminNoMfa);
      assertThat(noMfa).as("%s %s ADMIN without MFA", route[0], path).isEqualTo(403);
    }
    assertThat(
            count(
                "SELECT count(*) FROM back_office.admin_audit_entry WHERE target_id = ?",
                someId.toString()))
        .isEqualTo(auditBefore);

    String officer = officerHeader();
    assertThat(status(HttpMethod.GET, ADMIN + "/verification-queue", officer)).isEqualTo(200);
    assertThat(status(HttpMethod.GET, ADMIN + "/system-settings", officer)).isEqualTo(403);
    assertThat(status(HttpMethod.GET, ADMIN + "/audit-entries", officer)).isEqualTo(403);
    assertThat(status(HttpMethod.POST, ADMIN + "/employers/" + someId + "/ban", officer))
        .isEqualTo(403);

    String policy = UUID.randomUUID() + ";roles=MATCHING_POLICY_OWNER;mfa=true";
    assertThat(status(HttpMethod.GET, ADMIN + "/matching-policy", policy)).isEqualTo(200);
    assertThat(status(HttpMethod.GET, ADMIN + "/system-settings", policy)).isEqualTo(403);

    String admin = adminHeader();
    assertThat(status(HttpMethod.GET, ADMIN + "/system-settings", admin)).isEqualTo(200);
    assertThat(status(HttpMethod.GET, ADMIN + "/audit-entries", admin)).isEqualTo(200);
  }

  // ---------------------------------------------------------------- audit log is insert-only

  @Test
  @DisplayName(
      "T-SYS-99 the audit log is insert-only: PUT, PATCH, DELETE and POST on /admin/audit-entries and /admin/audit-entries/{id} answer 405 and change nothing; a direct UPDATE or DELETE of a stored row is rejected by the database trigger and the row is unchanged")
  void auditLogIsInsertOnly() throws Exception {
    String admin = adminHeader();
    UUID target = UUID.randomUUID();
    ResponseEntity<String> refused =
        postJson(
            ADMIN + "/employers/" + target + "/ban", Map.of("reason", "ghost employer"), admin);
    assertThat(refused.getStatusCode().value()).as(refused.getBody()).isEqualTo(404);
    List<JsonNode> entries = auditOf(target.toString(), "BAN_EMPLOYER");
    assertThat(entries).hasSize(1);
    String id = entries.get(0).path("id").asText();
    String reason = entries.get(0).path("reason").asText();

    for (HttpMethod method :
        List.of(HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE, HttpMethod.POST)) {
      for (String path : List.of(ADMIN + "/audit-entries", ADMIN + "/audit-entries/" + id)) {
        assertThat(status(method, path, admin)).as("%s %s", method, path).isEqualTo(405);
      }
    }
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            jdbc.sql("UPDATE back_office.admin_audit_entry SET reason = 'edited' WHERE id = :i")
                .param("i", UUID.fromString(id))
                .update())
        .hasMessageContaining("audit");
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            jdbc.sql("DELETE FROM back_office.admin_audit_entry WHERE id = :i")
                .param("i", UUID.fromString(id))
                .update())
        .hasMessageContaining("audit");
    List<JsonNode> after = auditOf(target.toString(), "BAN_EMPLOYER");
    assertThat(after).hasSize(1);
    assertThat(after.get(0).path("reason").asText()).isEqualTo(reason);
  }

  // ---------------------------------------------------------------- helpers

  /** An activated EMPLOYER account with the recruiter role, not yet a member of any employer. */
  private Login givenActiveRecruiterAccount() {
    String email = "bo-rec-" + UUID.randomUUID() + "@example.ps";
    String mobile = nextMobile();
    var created =
        identityProvider.createUserAccount(
            new CreateUserAccountRequest(
                AccountType.EMPLOYER,
                Role.EMPLOYER_RECRUITER,
                email,
                mobile,
                PASSWORD.toCharArray(),
                Language.EN));
    assertThat(created.isSuccess()).as("create recruiter account").isTrue();
    activate(mobile);
    UserAccountId id = created.value();
    await(Duration.ofSeconds(20)).until(() -> "ACTIVE".equals(accountStatusOf(id.value())));
    return new Login(id, email, mobile);
  }

  private String officerHeader() {
    return UUID.randomUUID() + ";roles=VERIFICATION_OFFICER;mfa=true";
  }

  private int status(HttpMethod method, String path, String stubUser) {
    return sendJson(method, path, null, stubUser, null).getStatusCode().value();
  }

  /** The audit entries of one target and action, read through the real API (size 100). */
  private List<JsonNode> auditOf(String targetId, String action) throws Exception {
    ResponseEntity<String> r =
        get(
            ADMIN + "/audit-entries?targetId=" + targetId + "&action=" + action + "&size=100",
            adminHeader());
    assertThat(r.getStatusCode().value()).as(r.getBody()).isEqualTo(200);
    List<JsonNode> out = new ArrayList<>();
    body(r).path("items").forEach(out::add);
    return out;
  }

  private long auditCount(String targetId) {
    return count(
        "SELECT count(*) FROM back_office.admin_audit_entry WHERE target_id = ?", targetId);
  }

  private void assertRecordedEventHasNullReason(UUID auditEntryId) throws Exception {
    List<String> payloads =
        jdbc.sql(
                "SELECT payload::text FROM back_office.outbox"
                    + " WHERE event_type = 'ModerationActionRecorded' AND aggregate_id = :a")
            .param("a", auditEntryId.toString())
            .query(String.class)
            .list();
    assertThat(payloads).hasSize(1);
    JsonNode payload = json.readTree(payloads.get(0));
    assertThat(payload.path("action").asText()).isNotBlank();
    assertThat(payload.path("reason").isNull() || payload.path("reason").isMissingNode())
        .as("#38 reason must be null: %s", payload)
        .isTrue();
  }

  private UUID awaitEmployerEvent(UUID employerId, String type) {
    await(Duration.ofSeconds(30))
        .until(() -> !outboxEvents("employer", type, employerId).isEmpty());
    return outboxEvents("employer", type, employerId).get(0);
  }

  private String queueState(UUID employerId) {
    List<String> s =
        jdbc.sql("SELECT state FROM back_office.verification_queue_entry WHERE employer_id = :e")
            .param("e", employerId)
            .query(String.class)
            .list();
    return s.isEmpty() ? null : s.get(0);
  }

  private String employerStatus(UUID employerId) {
    return jdbc.sql("SELECT status FROM employer.employer WHERE id = :e")
        .param("e", employerId)
        .query(String.class)
        .single();
  }

  private String accountStatusOf(UUID userAccountId) {
    return jdbc.sql("SELECT status FROM identity_access.user_account WHERE user_account_id = :id")
        .param("id", userAccountId)
        .query(String.class)
        .single();
  }

  private String settingValue(String key) {
    return jdbc.sql("SELECT value FROM back_office.system_setting WHERE setting_key = :k")
        .param("k", key)
        .query(String.class)
        .single();
  }

  private static <T> T single(List<T> list) {
    assertThat(list).hasSize(1);
    return list.get(0);
  }
}
