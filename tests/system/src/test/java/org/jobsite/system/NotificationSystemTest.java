package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.api.JobPostingModerationApi;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.notification.domain.port.UnsubscribeTokens;
import org.jobsite.notification.infrastructure.config.NotificationModule;
import org.jobsite.system.support.NotificationFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * Wave 7: BC-15 notification running for real in the host (no stand-in exists for it). Every
 * journey creates its own seekers, employers and jobs and asserts only on its own ids. Events
 * travel through the real relay and the real BC-15 inbox; mails go through the real delivery worker
 * and the guarded logging stub gateway (the only gateway of Phase 1, no outbound network).
 */
class NotificationSystemTest extends NotificationFixtures {

  private static final String NOTIFICATIONS = "/api/v1/notifications";
  private static final String PREFERENCES = "/api/v1/notification-preferences/me";
  private static final String APPLICATIONS = "/api/v1/job-seekers/me/applications";
  private static final String ADMIN = "/api/v1/admin";
  private static final List<String> MANDATORY =
      List.of(
          "ACCOUNT_DELETION_CONFIRMATION",
          "ACCOUNT_DELETION_COMPLETED",
          "ACCOUNT_LOCKED_ALERT",
          "JOB_SUSPENDED",
          "EMPLOYER_VERIFICATION_REJECTED",
          "EMPLOYER_VERIFICATION_REVOKED");

  @Autowired java.util.List<HandlerSet> handlerSets;
  @Autowired JobPostingModerationApi moderation;
  @Autowired UnsubscribeTokens tokens;
  @Autowired org.jobsite.notification.application.process.DigestScheduler digest;

  // ---------------------------------------------------------------- wiring

  @Test
  @DisplayName(
      "T-SYS-100 BC-15 wiring: the notification schema is migrated by its own Flyway run (history with only successful migrations, kernel V0_1 outbox and inbox); BC-15 registers exactly 25 integration-event handlers, every name notification.On<Event>, each once; no other module registers a notification.* name and no handler name is registered twice in the host; the guarded stub is the only gateway")
  void wiring() {
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'notification'"
                    + " AND table_name IN ('flyway_schema_history', 'outbox', 'inbox',"
                    + " 'delivery', 'in_app_notification', 'pending_deletion_confirmation')"))
        .isEqualTo(6);
    assertThat(count("SELECT count(*) FROM notification.flyway_schema_history WHERE NOT success"))
        .isZero();
    assertThat(
            count("SELECT count(*) FROM notification.flyway_schema_history WHERE version = '0.1'"))
        .isOne();

    List<String> own = new ArrayList<>();
    List<String> all = new ArrayList<>();
    for (HandlerSet set : handlerSets) {
      for (IntegrationEventHandler<?> h : set.eventHandlers()) {
        all.add(set.module() + "/" + h.name());
        if (NotificationModule.ID.equals(set.module())) {
          own.add(h.name());
        } else {
          assertThat(h.name())
              .as("foreign handler of %s", set.module())
              .doesNotStartWith("notification.");
        }
      }
    }
    assertThat(own)
        .hasSize(25)
        .doesNotHaveDuplicates()
        .allMatch(n -> n.startsWith("notification.On"));
    assertThat(
            all.stream()
                .map(s -> s.substring(s.indexOf('/') + 1))
                .collect(Collectors.groupingBy(n -> n, Collectors.counting()))
                .entrySet()
                .stream()
                .filter(e -> e.getValue() > 1)
                .toList())
        .as("handler names registered more than once")
        .isEmpty();
    gateway(); // asserts the delegate under the guard is the logging stub
  }

  // ---------------------------------------------------------------- job applied

  @Test
  @DisplayName(
      "T-SYS-101 #40 JobApplied: the seeker gets an in-app item and an e-mail APPLICATION_CONFIRMATION, every member of the employer (owner and recruiter) gets an in-app item and an e-mail NEW_APPLICATION; the e-mails are DELIVERED through the stub gateway with a masked address and no raw address in the delivery log; the item is readable over REST by its owner only")
  void jobAppliedNotifiesSeekerAndEmployerMembers() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenMailableEmployer();
    Login recruiter = givenRecruiterOf(acme);
    UUID job = givenActivePosting(acme, postingBody(codes, "Notified Engineer", codes.skillA()));
    Login seeker = givenMailableSeeker();
    UUID seekerId = seeker.id().value();

    ResponseEntity<String> applied =
        postJson(APPLICATIONS, Map.of("jobPostingId", job), seekerHeader(seeker));
    assertThat(applied.getStatusCode().value()).as(applied.getBody()).isEqualTo(201);

    UUID owner = acme.owner();
    UUID rec = recruiter.id().value();
    awaitInApp(seekerId, "APPLICATION_CONFIRMATION");
    awaitInApp(owner, "NEW_APPLICATION");
    awaitInApp(rec, "NEW_APPLICATION");
    awaitDelivered(seekerId, "APPLICATION_CONFIRMATION", "EMAIL");
    awaitDelivered(owner, "NEW_APPLICATION", "EMAIL");
    awaitDelivered(rec, "NEW_APPLICATION", "EMAIL");
    assertThat(inAppCount(seekerId, "NEW_APPLICATION")).as("seeker gets no employer item").isZero();
    assertThat(inAppCount(owner, "APPLICATION_CONFIRMATION")).isZero();
    assertThat(deliveries(seekerId, "APPLICATION_CONFIRMATION")).hasSize(1);
    assertThat(deliveries(owner, "NEW_APPLICATION")).hasSize(1);

    Map<String, Object> mail = firstDelivery(seekerId, "APPLICATION_CONFIRMATION");
    assertThat((String) mail.get("masked_address"))
        .isNotBlank()
        .doesNotContain(seeker.email())
        .contains("*");
    assertThat((String) mail.get("params")).doesNotContain(seeker.email(), seeker.mobile());
    assertThat(mail.get("contact_source")).isEqualTo("LOOKUP");
    assertThat(((Number) mail.get("attempts")).intValue()).isOne();

    // REST: the seeker sees the item (title and body rendered), the unread count, mark read
    JsonNode list = page(get(NOTIFICATIONS, seekerHeader(seeker)));
    JsonNode item = single(list.path("items"), "APPLICATION_CONFIRMATION");
    assertThat(item.path("title").asText()).isNotBlank();
    assertThat(item.path("body").asText()).contains("Notified Engineer");
    assertThat(item.path("readAt").isNull()).isTrue();
    assertThat(
            body(get(NOTIFICATIONS + "/unread-count", seekerHeader(seeker))).path("count").asLong())
        .isGreaterThanOrEqualTo(1);
    // the employer member sees the employer item
    JsonNode ownerList = page(get(NOTIFICATIONS, acme.stub()));
    assertThat(texts(ownerList.path("items"), "type")).contains("NEW_APPLICATION");
    assertThat(texts(list.path("items"), "type")).doesNotContain("NEW_APPLICATION");
    assertNoBadNotificationInboxRows();
  }

  // ---------------------------------------------------------------- mandatory types

  @Test
  @DisplayName(
      "T-SYS-102 the six mandatory types are never suppressed by an opt-out: #43 AccountLocked (e-mail and, because the alert is essential, SMS ACCOUNT_LOCKED_ALERT; no in-app by policy), #28 JobSuspended (e-mail and in-app to the owner), #49 EmployerVerificationRejected and #50 EmployerVerificationRevoked (e-mail and in-app to the owner) are delivered although a stored preference switches the type off (the API itself refuses every switch-off of the six types with 400 NOTIFICATION_MANDATORY_NOT_OPTIONAL and leaves them enabled); the preferences view reports them mandatory; a non-mandatory type switched off is suppressed")
  void mandatoryTypesAreNeverSuppressed() throws Exception {
    // the preferences view: the six mandatory types are flagged, and cannot be switched off
    Login locked = givenMailableSeeker();
    JsonNode view = body(get(PREFERENCES, seekerHeader(locked)));
    Set<String> flagged = new java.util.LinkedHashSet<>();
    for (JsonNode t : view.path("types")) {
      if (t.path("mandatory").asBoolean()) {
        flagged.add(t.path("type").asText());
      }
    }
    assertThat(flagged).containsExactlyInAnyOrderElementsOf(MANDATORY);

    // the API refuses every switch-off of a mandatory type (400
    // NOTIFICATION_MANDATORY_NOT_OPTIONAL)
    for (String type : MANDATORY) {
      refuseOptOut(seekerHeader(locked), type);
    }
    // and the engine override is exercised end to end: stale rows that switch the types off (as an
    // older policy could have stored them) are ignored, the mails and items are still produced
    staleOptOut(locked.id().value(), "ACCOUNT_LOCKED_ALERT");
    UUID lockedId = locked.id().value();
    int status = 0;
    for (int i = 0; i < 12 && status != 423; i++) {
      status = logIn(locked.email(), "Wrong-" + PASSWORD).getStatusCode().value();
    }
    assertThat(status).as("the account is locked by wrong passwords").isEqualTo(423);
    awaitDelivered(lockedId, "ACCOUNT_LOCKED_ALERT", "EMAIL");
    awaitDelivered(lockedId, "ACCOUNT_LOCKED_ALERT", "SMS"); // essential: SMS without opt-in
    assertThat(deliveries(lockedId, "ACCOUNT_LOCKED_ALERT")).hasSize(2);
    assertThat(inAppCount(lockedId, "ACCOUNT_LOCKED_ALERT")).as("no in-app by policy").isZero();

    // #28 JobSuspended, #49 and #50 to the employer owner who switched the types off
    Codes codes = givenPublishedTaxonomy();
    Employer suspended = givenMailableEmployer();
    staleOptOut(suspended.owner(), "JOB_SUSPENDED");
    UUID job =
        givenActivePosting(suspended, postingBody(codes, "Suspended Notice", codes.skillA()));
    Result<Void> r =
        moderation.suspend(
            new JobPostingId(job), admin(), JobSuspensionReason.POLICY_VIOLATION, "note");
    assertThat(r.isSuccess()).as("suspend").isTrue();
    awaitDelivered(suspended.owner(), "JOB_SUSPENDED", "EMAIL");
    awaitInApp(suspended.owner(), "JOB_SUSPENDED");

    Employer rejected = givenMailableEmployer();
    staleOptOut(rejected.owner(), "EMPLOYER_VERIFICATION_REJECTED");
    awaitQueue(rejected.employerId());
    ResponseEntity<String> reject =
        postJson(
            ADMIN + "/verification-queue/" + rejected.employerId() + "/rejection",
            Map.of("reason", "documents unreadable"),
            officer());
    assertThat(reject.getStatusCode().value()).as(reject.getBody()).isEqualTo(200);
    awaitDelivered(rejected.owner(), "EMPLOYER_VERIFICATION_REJECTED", "EMAIL");
    awaitInApp(rejected.owner(), "EMPLOYER_VERIFICATION_REJECTED");

    Employer revoked = givenMailableEmployer();
    staleOptOut(revoked.owner(), "EMPLOYER_VERIFICATION_REVOKED");
    awaitQueue(revoked.employerId());
    assertThat(
            postJson(
                    ADMIN + "/verification-queue/" + revoked.employerId() + "/approval",
                    null,
                    officer())
                .getStatusCode()
                .value())
        .isEqualTo(200);
    ResponseEntity<String> revoke =
        postJson(
            ADMIN + "/employers/" + revoked.employerId() + "/verification-revocation",
            Map.of("reason", "registry mismatch"),
            officer());
    assertThat(revoke.getStatusCode().value()).as(revoke.getBody()).isEqualTo(200);
    awaitDelivered(revoked.owner(), "EMPLOYER_VERIFICATION_REVOKED", "EMAIL");
    awaitInApp(revoked.owner(), "EMPLOYER_VERIFICATION_REVOKED");

    // a type that is not mandatory IS suppressed by the same opt-out (the control case)
    Employer quiet = givenMailableEmployer();
    optOutOfAll(quiet.stub(), "EMPLOYER_WELCOME");
    optOutOfAll(quiet.stub(), "EMPLOYER_VERIFICATION_PENDING");
    // (welcome and pending mails of this employer arrive before or after the opt-out; the
    // deterministic control is a later event: an application on a posting of this employer)
    UUID quietJob = givenActivePosting(quiet, postingBody(codes, "Quiet Notice", codes.skillA()));
    optOutOfAll(quiet.stub(), "NEW_APPLICATION");
    Login seeker = givenMailableSeeker();
    assertThat(
            postJson(APPLICATIONS, Map.of("jobPostingId", quietJob), seekerHeader(seeker))
                .getStatusCode()
                .value())
        .isEqualTo(201);
    awaitDelivered(seeker.id().value(), "APPLICATION_CONFIRMATION", "EMAIL");
    assertThat(deliveries(quiet.owner(), "NEW_APPLICATION")).as("opted out: no mail").isEmpty();
    assertThat(inAppCount(quiet.owner(), "NEW_APPLICATION")).as("opted out: no item").isZero();
    assertNoBadNotificationInboxRows();
  }

  // ---------------------------------------------------------------- preferences and unsubscribe

  @Test
  @DisplayName(
      "T-SYS-103 preferences and unsubscribe: PUT /notification-preferences/me stores a choice and GET returns it; the SMS opt-in is stored; an unsubscribe token issued by the context (POST /notification-unsubscribes, no login) switches the e-mail of that type off, an unsubscribe of a mandatory type is refused, a forged token is refused; after the unsubscribe the next event of that type creates an in-app item and no e-mail")
  void preferencesAndUnsubscribe() throws Exception {
    Login seeker = givenMailableSeeker();
    UUID id = seeker.id().value();
    String h = seekerHeader(seeker);

    ResponseEntity<String> put =
        putJson(
            PREFERENCES,
            Map.of(
                "types",
                List.of(
                    Map.of(
                        "type",
                        "SEEKER_REACTIVATED",
                        "emailEnabled",
                        false,
                        "inAppEnabled",
                        true,
                        "emailFrequency",
                        "IMMEDIATE"))),
            h);
    assertThat(put.getStatusCode().value()).as(put.getBody()).isEqualTo(200);
    JsonNode stored = typeOf(body(get(PREFERENCES, h)), "SEEKER_REACTIVATED");
    assertThat(stored.path("emailEnabled").asBoolean()).isFalse();
    assertThat(stored.path("inAppEnabled").asBoolean()).isTrue();
    assertThat(
            putJson(PREFERENCES + "/sms-opt-in", Map.of("optIn", true), h).getStatusCode().value())
        .isEqualTo(204);
    assertThat(body(get(PREFERENCES, h)).path("smsOptIn").asBoolean()).isTrue();
    assertThat(
            putJson(
                    PREFERENCES,
                    Map.of(
                        "types",
                        List.of(
                            Map.of(
                                "type",
                                "NO_SUCH_TYPE",
                                "emailEnabled",
                                true,
                                "inAppEnabled",
                                true,
                                "emailFrequency",
                                "IMMEDIATE"))),
                    h)
                .getStatusCode()
                .value())
        .isEqualTo(400);
    assertThat(putJson(PREFERENCES, Map.of("types", List.of()), null).getStatusCode().value())
        .isEqualTo(401);

    // unsubscribe by token, without a session
    String token = tokenOf("APPLICATION_STATUS_CHANGED", seeker);
    ResponseEntity<String> unsub =
        postJson("/api/v1/notification-unsubscribes", Map.of("token", token), null);
    assertThat(unsub.getStatusCode().value()).as(unsub.getBody()).isEqualTo(204);
    JsonNode after = typeOf(body(get(PREFERENCES, h)), "APPLICATION_STATUS_CHANGED");
    assertThat(after.path("emailEnabled").asBoolean()).isFalse();
    assertThat(after.path("inAppEnabled").asBoolean()).isTrue();
    // the unsubscribe is idempotent
    assertThat(
            postJson("/api/v1/notification-unsubscribes", Map.of("token", token), null)
                .getStatusCode()
                .value())
        .isEqualTo(204);
    // a mandatory type cannot be unsubscribed, a forged token is refused
    ResponseEntity<String> mandatory =
        postJson(
            "/api/v1/notification-unsubscribes",
            Map.of("token", tokenOf("ACCOUNT_LOCKED_ALERT", seeker)),
            null);
    assertThat(mandatory.getStatusCode().value()).as(mandatory.getBody()).isEqualTo(400);
    assertThat(body(mandatory).path("code").asText())
        .isEqualTo("NOTIFICATION_MANDATORY_NOT_OPTIONAL");
    ResponseEntity<String> forged =
        postJson("/api/v1/notification-unsubscribes", Map.of("token", token + "x"), null);
    assertThat(forged.getStatusCode().value()).as(forged.getBody()).isEqualTo(400);
    assertThat(body(forged).path("code").asText())
        .isEqualTo("NOTIFICATION_INVALID_UNSUBSCRIBE_TOKEN");
    assertThat(
            count(
                "SELECT count(*) FROM notification.notification_preference WHERE user_account_id = ?"
                    + " AND notification_type = 'ACCOUNT_LOCKED_ALERT'",
                id))
        .isZero();
  }

  // ---------------------------------------------------------------- in-app REST

  @Test
  @DisplayName(
      "T-SYS-104 in-app REST: list, unread count, mark one read, mark all read and delete work for the owning user only; another user gets 404 on read and delete of the item (no row changes) and sees none of it in the list; an anonymous caller gets 401; mark-all-read changes only the caller's items")
  void inAppRestIsOwnerOnly() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenMailableEmployer();
    UUID job1 = givenActivePosting(acme, postingBody(codes, "Inbox One", codes.skillA()));
    UUID job2 = givenActivePosting(acme, postingBody(codes, "Inbox Two", codes.skillA()));
    Login seeker = givenMailableSeeker();
    Login other = givenMailableSeeker();
    UUID id = seeker.id().value();
    UUID otherId = other.id().value();
    assertThat(
            postJson(APPLICATIONS, Map.of("jobPostingId", job1), seekerHeader(seeker))
                .getStatusCode()
                .value())
        .isEqualTo(201);
    assertThat(
            postJson(APPLICATIONS, Map.of("jobPostingId", job2), seekerHeader(seeker))
                .getStatusCode()
                .value())
        .isEqualTo(201);
    await(Duration.ofSeconds(30)).until(() -> inAppCount(id, "APPLICATION_CONFIRMATION") == 2);
    // give the other user an unread item of her own (welcome-style: her own application)
    assertThat(
            postJson(APPLICATIONS, Map.of("jobPostingId", job1), seekerHeader(other))
                .getStatusCode()
                .value())
        .isEqualTo(201);
    awaitInApp(otherId, "APPLICATION_CONFIRMATION");

    JsonNode mine = page(get(NOTIFICATIONS + "?unreadOnly=true", seekerHeader(seeker)));
    List<String> ids = new ArrayList<>();
    mine.path("items")
        .forEach(n -> {
          if ("APPLICATION_CONFIRMATION".equals(n.path("type").asText())) {
            ids.add(n.path("id").asText());
          }
        });
    assertThat(ids).hasSize(2);
    String first = ids.get(0);
    String second = ids.get(1);
    long unreadBefore =
        body(get(NOTIFICATIONS + "/unread-count", seekerHeader(seeker))).path("count").asLong();
    // exact: every unread item of this fresh user is in the unread list (welcome item included)
    assertThat(unreadBefore).isEqualTo(mine.path("items").size());
    String otherItem =
        jdbc.sql(
                "SELECT id::text FROM notification.in_app_notification WHERE recipient_id = :r"
                    + " AND notification_type = 'APPLICATION_CONFIRMATION'")
            .param("r", otherId)
            .query(String.class)
            .single();
    assertThat(ids).as("the other user's item is not listed").doesNotContain(otherItem);
    assertThat(texts(mine.path("items"), "id")).doesNotContain(otherItem);

    // another user: read and delete answer 404 (or 403) and change nothing
    for (HttpMethod m : List.of(HttpMethod.POST, HttpMethod.DELETE)) {
      String path = NOTIFICATIONS + "/" + first + (m == HttpMethod.POST ? "/read" : "");
      ResponseEntity<String> r = sendJson(m, path, null, seekerHeader(other), null);
      assertThat(r.getStatusCode().value())
          .as("%s by another user: %s", m, r.getBody())
          .isEqualTo(404);
      assertThat(sendJson(m, path, null, null, null).getStatusCode().value())
          .as("anonymous %s", m)
          .isEqualTo(401);
    }
    assertThat(
            count(
                "SELECT count(*) FROM notification.in_app_notification WHERE id = ?::uuid"
                    + " AND read_at IS NULL AND deleted_at IS NULL",
                first))
        .isOne();
    assertThat(get(NOTIFICATIONS, null).getStatusCode().value()).isEqualTo(401);

    // the owner reads one: unread count drops by one
    assertThat(
            postJson(NOTIFICATIONS + "/" + first + "/read", null, seekerHeader(seeker))
                .getStatusCode()
                .value())
        .isEqualTo(204);
    assertThat(
            body(get(NOTIFICATIONS + "/unread-count", seekerHeader(seeker))).path("count").asLong())
        .isEqualTo(unreadBefore - 1);

    // mark-all-read by the other user does not touch mine; mine does, then the unread count is 0
    ResponseEntity<String> otherAll =
        postJson(NOTIFICATIONS + "/read-all", null, seekerHeader(other));
    assertThat(otherAll.getStatusCode().value()).as(otherAll.getBody()).isEqualTo(200);
    assertThat(
            count(
                "SELECT count(*) FROM notification.in_app_notification WHERE id = ?::uuid"
                    + " AND read_at IS NULL",
                second))
        .isOne();
    ResponseEntity<String> all = postJson(NOTIFICATIONS + "/read-all", null, seekerHeader(seeker));
    assertThat(all.getStatusCode().value()).as(all.getBody()).isEqualTo(200);
    assertThat(body(all).path("count").asLong()).isEqualTo(unreadBefore - 1);
    assertThat(
            body(get(NOTIFICATIONS + "/unread-count", seekerHeader(seeker))).path("count").asLong())
        .isZero();
    assertThat(page(get(NOTIFICATIONS + "?unreadOnly=true", seekerHeader(seeker))).path("items"))
        .isEmpty();

    // delete: soft delete, gone from the list
    assertThat(
            sendJson(
                    HttpMethod.DELETE,
                    NOTIFICATIONS + "/" + second,
                    null,
                    seekerHeader(seeker),
                    null)
                .getStatusCode()
                .value())
        .isEqualTo(204);
    assertThat(texts(page(get(NOTIFICATIONS, seekerHeader(seeker))).path("items"), "id"))
        .doesNotContain(second);
    assertThat(texts(page(get(NOTIFICATIONS, seekerHeader(other))).path("items"), "id"))
        .doesNotContain(first, second);
  }

  // ---------------------------------------------------------------- digest

  @Test
  @DisplayName(
      "T-SYS-105 digest: a seeker who chose DIGEST for APPLICATION_CONFIRMATION gets in-app items at once and no immediate e-mail; one digest run (DigestScheduler.runOnce) sends exactly one digest e-mail DELIVERED through the stub, marks both items digested, and a second run sends nothing more to the seeker")
  void digestRun() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenMailableEmployer();
    UUID job1 = givenActivePosting(acme, postingBody(codes, "Digest One", codes.skillA()));
    UUID job2 = givenActivePosting(acme, postingBody(codes, "Digest Two", codes.skillA()));
    Login seeker = givenMailableSeeker();
    UUID id = seeker.id().value();
    String h = seekerHeader(seeker);
    ResponseEntity<String> put =
        putJson(
            PREFERENCES,
            Map.of(
                "types",
                List.of(
                    Map.of(
                        "type",
                        "APPLICATION_CONFIRMATION",
                        "emailEnabled",
                        true,
                        "inAppEnabled",
                        true,
                        "emailFrequency",
                        "DIGEST"))),
            h);
    assertThat(put.getStatusCode().value()).as(put.getBody()).isEqualTo(200);
    assertThat(postJson(APPLICATIONS, Map.of("jobPostingId", job1), h).getStatusCode().value())
        .isEqualTo(201);
    assertThat(postJson(APPLICATIONS, Map.of("jobPostingId", job2), h).getStatusCode().value())
        .isEqualTo(201);
    await(Duration.ofSeconds(30))
        .until(() ->
            count(
                    "SELECT count(*) FROM notification.digest_item WHERE recipient_id = ?"
                        + " AND digested_at IS NULL",
                    id)
                == 2);
    assertThat(inAppCount(id, "APPLICATION_CONFIRMATION")).isEqualTo(2);
    assertThat(deliveries(id, "APPLICATION_CONFIRMATION")).as("no immediate e-mail").isEmpty();

    digest.runOnce();

    assertThat(
            count(
                "SELECT count(*) FROM notification.digest_item WHERE recipient_id = ?"
                    + " AND digested_at IS NOT NULL AND digest_delivery_id IS NOT NULL",
                id))
        .isEqualTo(2);
    List<Map<String, Object>> sent =
        rows(
            "SELECT id, notification_type, channel, status FROM notification.delivery"
                + " WHERE recipient_id = ? AND id IN (SELECT digest_delivery_id FROM"
                + " notification.digest_item WHERE recipient_id = ?)",
            id,
            id);
    assertThat(sent).hasSize(1);
    assertThat(sent.get(0).get("channel")).isEqualTo("EMAIL");
    UUID digestDelivery = (UUID) sent.get(0).get("id");
    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(
                    jdbc.sql("SELECT status FROM notification.delivery WHERE id = :i")
                        .param("i", digestDelivery)
                        .query(String.class)
                        .single())
                .isEqualTo("DELIVERED"));
    long deliveriesBefore =
        count("SELECT count(*) FROM notification.delivery WHERE recipient_id = ?", id);
    digest.runOnce();
    assertThat(count("SELECT count(*) FROM notification.delivery WHERE recipient_id = ?", id))
        .as("a second run has nothing left for the seeker")
        .isEqualTo(deliveriesBefore);
  }

  // ---------------------------------------------------------------- retries and the guard

  @Test
  @DisplayName(
      "T-SYS-106 a provider outage is retried with the fixed backoff 1 m, 5 m, 15 m, 1 h: the delivery stays PENDING with attempts 1..4 and last_error_code GATEWAY_UNAVAILABLE, the fifth failed attempt makes it FAILED, publishes exactly one #44 NotificationDeliveryFailed (code only, no address) and the in-app item stays; other recipients are not affected")
  void failedDeliveryIsRetriedUpToFiveTimes() throws Exception {
    Login seeker = givenMailableSeeker();
    UUID id = seeker.id().value();
    Login bystander = givenMailableSeeker();
    gateway().script(id, Mode.UNAVAILABLE);
    try {
      Codes codes = givenPublishedTaxonomy();
      Employer acme = givenMailableEmployer();
      UUID job = givenActivePosting(acme, postingBody(codes, "Retry Notice", codes.skillA()));
      assertThat(
              postJson(APPLICATIONS, Map.of("jobPostingId", job), seekerHeader(seeker))
                  .getStatusCode()
                  .value())
          .isEqualTo(201);
      assertThat(
              postJson(APPLICATIONS, Map.of("jobPostingId", job), seekerHeader(bystander))
                  .getStatusCode()
                  .value())
          .isEqualTo(201);
      awaitDelivered(bystander.id().value(), "APPLICATION_CONFIRMATION", "EMAIL");

      Duration[] backoff = {
        Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15), Duration.ofHours(1)
      };
      for (int attempt = 1; attempt <= 4; attempt++) {
        int n = attempt;
        await(Duration.ofSeconds(30))
            .untilAsserted(() -> {
              Map<String, Object> d = firstDelivery(id, "APPLICATION_CONFIRMATION");
              assertThat(((Number) d.get("attempts")).intValue()).isEqualTo(n);
              assertThat(d.get("status")).isEqualTo("PENDING");
              assertThat(d.get("last_error_code")).isEqualTo("NOTIFICATION_GATEWAY_UNAVAILABLE");
            });
        clock.advance(backoff[attempt - 1].plusSeconds(1));
      }
      await(Duration.ofSeconds(30))
          .untilAsserted(() -> {
            Map<String, Object> d = firstDelivery(id, "APPLICATION_CONFIRMATION");
            assertThat(d.get("status")).isEqualTo("FAILED");
            assertThat(((Number) d.get("attempts")).intValue()).isEqualTo(5);
          });
      UUID deliveryId = (UUID) firstDelivery(id, "APPLICATION_CONFIRMATION").get("id");
      List<Map<String, Object>> failed =
          rows(
              "SELECT event_id, payload::text AS payload FROM notification.outbox"
                  + " WHERE event_type = 'NotificationDeliveryFailed' AND payload::text LIKE ?",
              "%" + deliveryId + "%");
      assertThat(failed).as("exactly one #44").hasSize(1);
      assertThat((String) failed.get(0).get("payload"))
          .contains("NOTIFICATION_GATEWAY_UNAVAILABLE", "EMAIL")
          .doesNotContain(seeker.email(), "@");
      assertThat(inAppCount(id, "APPLICATION_CONFIRMATION")).isOne();
      assertThat(gateway().callThreads(id)).hasSize(5);
    } finally {
      gateway().clear(id);
    }
  }

  @Test
  @DisplayName(
      "T-SYS-107 the guarded gateway: a provider call that hangs is cut off by the guard after the configured timeout (PT2S in profile it) on its own notification-gateway thread, the delivery records GATEWAY_UNAVAILABLE and stays PENDING for a retry; the only delegate under the guard is the logging stub, so nothing external is called")
  void hangingProviderIsCutOffByTheGuard() throws Exception {
    Login seeker = givenMailableSeeker();
    UUID id = seeker.id().value();
    gateway().script(id, Mode.HANG);
    try {
      Codes codes = givenPublishedTaxonomy();
      Employer acme = givenMailableEmployer();
      UUID job = givenActivePosting(acme, postingBody(codes, "Timeout Notice", codes.skillA()));
      assertThat(
              postJson(APPLICATIONS, Map.of("jobPostingId", job), seekerHeader(seeker))
                  .getStatusCode()
                  .value())
          .isEqualTo(201);
      await(Duration.ofSeconds(30))
          .untilAsserted(() -> {
            Map<String, Object> d = firstDelivery(id, "APPLICATION_CONFIRMATION");
            assertThat(((Number) d.get("attempts")).intValue()).isOne();
            assertThat(d.get("status")).isEqualTo("PENDING");
            assertThat(d.get("last_error_code")).isEqualTo("NOTIFICATION_GATEWAY_UNAVAILABLE");
          });
      assertThat(gateway().callThreads(id))
          .hasSize(1)
          .allMatch(t -> t.equals("notification-gateway"));
    } finally {
      gateway().clear(id);
    }
  }

  @Test
  @DisplayName(
      "T-SYS-110 INV-BC15-06 an account whose e-mail is not verified gets the in-app item but the e-mail delivery is SKIPPED NOTIFICATION_EMAIL_NOT_VERIFIED without any provider call, and a mandatory e-mail (ACCOUNT_LOCKED_ALERT) is skipped the same way while its essential SMS (verified mobile) is delivered")
  void unverifiedEmailIsSkipped() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenMailableEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Unverified Notice", codes.skillA()));
    Login seeker = givenActiveSeeker(); // deliberately no verifyEmail
    UUID id = seeker.id().value();
    gateway().script(id, Mode.RECORD);

    assertThat(
            postJson(APPLICATIONS, Map.of("jobPostingId", job), seekerHeader(seeker))
                .getStatusCode()
                .value())
        .isEqualTo(201);
    awaitInApp(id, "APPLICATION_CONFIRMATION");
    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(deliveryStatus(id, "APPLICATION_CONFIRMATION", "EMAIL"))
                .isEqualTo("SKIPPED"));
    Map<String, Object> mail = firstDelivery(id, "APPLICATION_CONFIRMATION");
    assertThat(mail.get("last_error_code")).isEqualTo("NOTIFICATION_EMAIL_NOT_VERIFIED");
    assertThat(mail.get("masked_address")).isNull();

    int status = 0;
    for (int i = 0; i < 12 && status != 423; i++) {
      status = logIn(seeker.email(), "Wrong-" + PASSWORD).getStatusCode().value();
    }
    assertThat(status).isEqualTo(423);
    awaitDelivered(id, "ACCOUNT_LOCKED_ALERT", "SMS");
    assertThat(deliveryStatus(id, "ACCOUNT_LOCKED_ALERT", "EMAIL")).isEqualTo("SKIPPED");
    assertThat(firstDelivery(id, "ACCOUNT_LOCKED_ALERT").get("last_error_code"))
        .isEqualTo("NOTIFICATION_EMAIL_NOT_VERIFIED");
    assertThat(gateway().callThreads(id))
        .as("only the SMS reached the provider, the skipped e-mails did not")
        .hasSize(1);
  }

  // ---------------------------------------------------------------- helpers

  /** A non-mandatory type is switched off over REST (200). */
  private void optOutOfAll(String stubUser, String type) {
    ResponseEntity<String> r = putOptOut(stubUser, type);
    assertThat(r.getStatusCode().value()).as(r.getBody()).isEqualTo(200);
  }

  /** The switch-off of a mandatory type is refused with 400 and the type stays enabled. */
  private void refuseOptOut(String stubUser, String type) throws Exception {
    ResponseEntity<String> r = putOptOut(stubUser, type);
    assertThat(r.getStatusCode().value()).as("%s: %s", type, r.getBody()).isEqualTo(400);
    assertThat(body(r).path("code").asText())
        .as(type)
        .isEqualTo("NOTIFICATION_MANDATORY_NOT_OPTIONAL");
    JsonNode view = typeOf(body(get(PREFERENCES, stubUser)), type);
    assertThat(view.path("mandatory").asBoolean()).isTrue();
    assertThat(view.path("emailEnabled").asBoolean()).as("%s stays enabled", type).isTrue();
  }

  private ResponseEntity<String> putOptOut(String stubUser, String type) {
    return putJson(
        PREFERENCES,
        Map.of(
            "types",
            List.of(
                Map.of(
                    "type",
                    type,
                    "emailEnabled",
                    false,
                    "inAppEnabled",
                    false,
                    "emailFrequency",
                    "IMMEDIATE"))),
        stubUser);
  }

  /** Seeds a stored preference that switches the type off, as the API would never accept now. */
  private void staleOptOut(UUID user, String type) {
    jdbc.sql(
            "INSERT INTO notification.notification_preferences (user_account_id, sms_opted_in,"
                + " version) VALUES (:u, false, 0) ON CONFLICT DO NOTHING")
        .param("u", user)
        .update();
    jdbc.sql(
            "INSERT INTO notification.notification_preference (user_account_id,"
                + " notification_type, email_enabled, in_app_enabled, email_frequency, updated_at)"
                + " VALUES (:u, :t, false, false, 'IMMEDIATE', now())")
        .param("u", user)
        .param("t", type)
        .update();
  }

  private void awaitQueue(UUID employerId) {
    await(Duration.ofSeconds(30))
        .until(() ->
            count(
                    "SELECT count(*) FROM back_office.verification_queue_entry WHERE employer_id = ?",
                    employerId)
                == 1);
  }

  private String officer() {
    return UUID.randomUUID() + ";roles=VERIFICATION_OFFICER;mfa=true";
  }

  private AdminId admin() {
    String header = adminHeader();
    return new AdminId(UUID.fromString(header.substring(0, header.indexOf(';'))));
  }

  private String tokenOf(String type, Login user) {
    return tokens.issue(
        user.id(), org.jobsite.notification.domain.model.NotificationType.valueOf(type));
  }

  private static JsonNode typeOf(JsonNode view, String type) {
    for (JsonNode t : view.path("types")) {
      if (type.equals(t.path("type").asText())) {
        return t;
      }
    }
    throw new AssertionError("type " + type + " missing in " + view);
  }

  private static JsonNode single(JsonNode items, String type) {
    List<JsonNode> hit = new ArrayList<>();
    items.forEach(n -> {
      if (type.equals(n.path("type").asText())) {
        hit.add(n);
      }
    });
    assertThat(hit).as("items of type %s", type).hasSize(1);
    return hit.get(0);
  }
}
