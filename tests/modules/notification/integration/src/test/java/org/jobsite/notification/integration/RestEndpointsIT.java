package org.jobsite.notification.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.port.UnsubscribeTokens;
import org.jobsite.notification.integration.support.NotificationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The REST controllers of package §12 with the real filter chain and stub security: T-BC15-I06
 * (authentication and roles), I05 (SSE) and the endpoint behaviour behind AC-BC15-05, -06, -07,
 * -08, -09, -10, -18 and -23.
 */
class RestEndpointsIT extends NotificationIntegrationTest {

  private static final String BASE = "/api/v1";

  @Autowired private UnsubscribeTokens unsubscribeTokens;

  private MockHttpServletResponse call(MockHttpServletRequestBuilder request, String stub)
      throws Exception {
    if (stub != null) {
      request = request.header(STUB_HEADER, stub);
    }
    return mvc.perform(request).andReturn().getResponse();
  }

  private MockHttpServletResponse json(
      MockHttpServletRequestBuilder request, String stub, String body) throws Exception {
    return call(request.contentType(MediaType.APPLICATION_JSON).content(body), stub);
  }

  private String seekerStub(JobSeekerId seeker) {
    return stubUser(accountOf(seeker), "JOB_SEEKER");
  }

  private JobSeekerId seekerWithWelcome() throws Exception {
    JobSeekerId seeker = givenSeeker();
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new JobSeekerRegistered(seeker, Language.EN, clock.instant())),
        "notification.OnJobSeekerRegistered");
    return seeker;
  }

  // ------------------------------------------------------------------ I06

  @Test
  @DisplayName(
      "T-BC15-I06 AC-BC15-10 AC-BC15-13 every user endpoint answers 401 without authentication: list, unread-count, stream, read, read-all, delete, GET and PUT preferences, PUT sms-opt-in")
  void userEndpointsNeedAuthentication() throws Exception {
    UUID any = UUID.randomUUID();
    assertThat(call(get(BASE + "/notifications"), null).getStatus()).isEqualTo(401);
    assertThat(call(get(BASE + "/notifications/unread-count"), null).getStatus()).isEqualTo(401);
    assertThat(call(get(BASE + "/notifications/stream"), null).getStatus()).isEqualTo(401);
    assertThat(call(post(BASE + "/notifications/" + any + "/read"), null).getStatus())
        .isEqualTo(401);
    assertThat(call(post(BASE + "/notifications/read-all"), null).getStatus()).isEqualTo(401);
    assertThat(call(delete(BASE + "/notifications/" + any), null).getStatus()).isEqualTo(401);
    assertThat(call(get(BASE + "/notification-preferences/me"), null).getStatus()).isEqualTo(401);
    assertThat(json(put(BASE + "/notification-preferences/me"), null, "{\"types\":[]}").getStatus())
        .isEqualTo(401);
    assertThat(
            json(put(BASE + "/notification-preferences/me/sms-opt-in"), null, "{\"optIn\":true}")
                .getStatus())
        .isEqualTo(401);
  }

  @Test
  @DisplayName(
      "T-BC15-I06 AC-BC15-05 AC-BC15-18 the admin endpoints answer 403 for a JOB_SEEKER, 403 COMMON_MFA_REQUIRED for an ADMIN without MFA, and 200 for an ADMIN with MFA; 401 without authentication")
  void adminEndpointsNeedAdminWithMfa() throws Exception {
    String seeker = seekerStub(givenSeeker());
    String[] paths = {
      BASE + "/admin/notification-templates",
      BASE + "/admin/notification-templates/new-match",
      BASE + "/admin/notification-deliveries"
    };
    for (String path : paths) {
      assertThat(call(get(path), null).getStatus()).as(path).isEqualTo(401);
      assertThat(call(get(path), seeker).getStatus()).as(path).isEqualTo(403);
      assertProblem(call(get(path), stubAdmin(false)), 403, "COMMON_MFA_REQUIRED");
      assertThat(call(get(path), stubAdmin(true)).getStatus()).as(path).isEqualTo(200);
    }
    assertThat(
            json(
                    put(BASE + "/admin/notification-templates/new-match/EMAIL/EN"),
                    seeker,
                    "{\"subject\":\"s\",\"body\":\"b\"}")
                .getStatus())
        .isEqualTo(403);
    assertProblem(
        json(
            post(BASE + "/admin/notification-templates/new-match/EMAIL/EN/preview"),
            stubAdmin(false),
            "{\"params\":{}}"),
        403,
        "COMMON_MFA_REQUIRED");
  }

  @Test
  @DisplayName(
      "T-BC15-I06 T-BC15-A15 AC-BC15-06 the unsubscribe endpoint works as GUEST: a token issued for U and NEW_MATCH turns U's email for NEW_MATCH off (visible in GET preferences) with 204; a garbage token is 400 NOTIFICATION_INVALID_UNSUBSCRIBE_TOKEN")
  void unsubscribeAsGuest() throws Exception {
    JobSeekerId seeker = givenSeeker();
    UserAccountId user = accountOf(seeker);
    String token = unsubscribeTokens.issue(user, NotificationType.NEW_MATCH);

    MockHttpServletResponse ok =
        json(post(BASE + "/notification-unsubscribes"), null, "{\"token\":\"" + token + "\"}");
    MockHttpServletResponse bad =
        json(post(BASE + "/notification-unsubscribes"), null, "{\"token\":\"not-a-token\"}");

    assertThat(ok.getStatus()).isEqualTo(204);
    assertProblem(bad, 400, "NOTIFICATION_INVALID_UNSUBSCRIBE_TOKEN");
    JsonNode prefs = body(call(get(BASE + "/notification-preferences/me"), seekerStub(seeker)));
    JsonNode match = typeRow(prefs, "NEW_MATCH");
    assertThat(match.path("emailEnabled").asBoolean()).isFalse();
    assertThat(match.path("inAppEnabled").asBoolean()).isTrue();
  }

  private static JsonNode typeRow(JsonNode prefs, String type) {
    for (JsonNode row : prefs.path("types")) {
      if (row.path("type").asText().equals(type)) {
        return row;
      }
    }
    throw new AssertionError("no row for " + type + " in " + prefs);
  }

  // ------------------------------------------------------------------ in-app

  @Test
  @DisplayName(
      "T-BC15-A17 T-BC15-A18 AC-BC15-10 AC-BC15-11 AC-BC15-12 AC-BC15-13 the seeker's list shows the welcome item (type, category, rendered title and body, createdAt, readAt null) as a kernel page, unread-count is 1; marking it read is 204 and the count 0; read-all then marks nothing (count 0); deleting it is 204 and the list is empty; another user's id is 404 NOTIFICATION_NOT_FOUND")
  void inAppLifecycle() throws Exception {
    JobSeekerId seeker = seekerWithWelcome();
    String stub = seekerStub(seeker);
    String other = seekerStub(givenSeeker());

    JsonNode page = body(call(get(BASE + "/notifications?page=0&size=10"), stub));
    assertThat(page.path("totalItems").asLong()).isEqualTo(1);
    assertThat(page.path("page").asInt()).isZero();
    assertThat(page.path("size").asInt()).isEqualTo(10);
    JsonNode item = page.path("items").get(0);
    assertThat(item.path("type").asText()).isEqualTo("SEEKER_WELCOME");
    assertThat(item.path("category").asText()).isEqualTo("ACCOUNT");
    assertThat(item.path("title").asText()).isNotBlank();
    assertThat(item.path("body").asText()).isNotBlank();
    assertThat(item.path("createdAt").asText()).isNotBlank();
    assertThat(item.path("readAt").isNull()).isTrue();
    String id = item.path("id").asText();
    assertThat(body(call(get(BASE + "/notifications/unread-count"), stub)).path("count").asLong())
        .isEqualTo(1);

    assertProblem(
        call(post(BASE + "/notifications/" + id + "/read"), other), 404, "NOTIFICATION_NOT_FOUND");
    assertProblem(
        call(delete(BASE + "/notifications/" + id), other), 404, "NOTIFICATION_NOT_FOUND");
    assertThat(call(post(BASE + "/notifications/" + id + "/read"), stub).getStatus())
        .isEqualTo(204);
    assertThat(body(call(get(BASE + "/notifications/unread-count"), stub)).path("count").asLong())
        .isZero();
    assertThat(body(call(post(BASE + "/notifications/read-all"), stub)).path("count").asLong())
        .isZero();
    assertThat(
            body(call(get(BASE + "/notifications?unreadOnly=true&page=0&size=10"), stub))
                .path("totalItems")
                .asLong())
        .isZero();

    assertThat(call(delete(BASE + "/notifications/" + id), stub).getStatus()).isEqualTo(204);
    assertThat(
            body(call(get(BASE + "/notifications?page=0&size=10"), stub))
                .path("totalItems")
                .asLong())
        .isZero();
    assertProblem(
        call(post(BASE + "/notifications/" + id + "/read"), stub), 404, "NOTIFICATION_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "T-BC15-A18 AC-BC15-13 an unread item is marked read by read-all, whose response counts the items it changed (1)")
  void readAll() throws Exception {
    JobSeekerId seeker = seekerWithWelcome();
    String stub = seekerStub(seeker);

    JsonNode marked = body(call(post(BASE + "/notifications/read-all"), stub));

    assertThat(marked.path("count").asLong()).isEqualTo(1);
    assertThat(body(call(get(BASE + "/notifications/unread-count"), stub)).path("count").asLong())
        .isZero();
  }

  // ------------------------------------------------------------------ I05 SSE

  @Test
  @DisplayName(
      "T-BC15-I05 AC-BC15-10 an open SSE stream of the seeker receives a notification event for a new in-app item within 2 seconds, its data being the item (type SEEKER_WELCOME); a stream of another user receives nothing of it")
  void sseStream() throws Exception {
    JobSeekerId seeker = givenSeeker();
    MvcResult stream =
        mvc.perform(
                get(BASE + "/notifications/stream")
                    .header(STUB_HEADER, seekerStub(seeker))
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andReturn();
    MvcResult strangers =
        mvc.perform(
                get(BASE + "/notifications/stream")
                    .header(STUB_HEADER, seekerStub(givenSeeker()))
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andReturn();
    try {
      assertThat(stream.getRequest().isAsyncStarted()).isTrue();

      deliver(
          JOB_SEEKER_PROFILE,
          envelope(new JobSeekerRegistered(seeker, Language.EN, clock.instant())));

      await(Duration.ofSeconds(2))
          .until(() ->
              stream.getResponse().getContentAsString().matches("(?s).*event:\\s*notification.*"));
      String content = stream.getResponse().getContentAsString();
      assertThat(content).contains("SEEKER_WELCOME");
      assertThat(strangers.getResponse().getContentAsString()).doesNotContain("SEEKER_WELCOME");
    } finally {
      // complete the emitters so the cached context keeps no open stream
      stream.getRequest().getAsyncContext().complete();
      strangers.getRequest().getAsyncContext().complete();
    }
  }

  // ------------------------------------------------------------------ preferences

  @Test
  @DisplayName(
      "T-BC15-A16 T-BC15-A21 AC-BC15-07 AC-BC15-09 GET preferences lists the 25 types with their flags; the six mandatory types are mandatory, only ACCOUNT_LOCKED_ALERT is essential and allows SMS; PUT of email off for NEW_MATCH is reflected; PUT of a mandatory type with email off is 400 NOTIFICATION_MANDATORY_NOT_OPTIONAL and changes nothing; a NOT_ALLOWED channel is 400 NOTIFICATION_CHANNEL_NOT_ALLOWED")
  void preferences() throws Exception {
    JobSeekerId seeker = givenSeeker();
    String stub = seekerStub(seeker);

    JsonNode prefs = body(call(get(BASE + "/notification-preferences/me"), stub));
    assertThat(prefs.path("types")).hasSize(25);
    assertThat(prefs.path("smsOptIn").asBoolean()).isFalse();
    int mandatory = 0;
    for (JsonNode row : prefs.path("types")) {
      if (row.path("mandatory").asBoolean()) {
        mandatory++;
      }
      boolean locked = row.path("type").asText().equals("ACCOUNT_LOCKED_ALERT");
      assertThat(row.path("essential").asBoolean()).as(row.path("type").asText()).isEqualTo(locked);
      assertThat(row.path("allowedChannels").toString().contains("SMS"))
          .as(row.path("type").asText())
          .isEqualTo(locked);
    }
    assertThat(mandatory).isEqualTo(6);

    JsonNode changed =
        body(
            json(
                put(BASE + "/notification-preferences/me"),
                stub,
                "{\"types\":[{\"type\":\"NEW_MATCH\",\"emailEnabled\":false,\"inAppEnabled\":true,\"emailFrequency\":\"DIGEST\"}]}"));
    assertThat(typeRow(changed, "NEW_MATCH").path("emailEnabled").asBoolean()).isFalse();

    assertProblem(
        json(
            put(BASE + "/notification-preferences/me"),
            stub,
            "{\"types\":[{\"type\":\"JOB_SUSPENDED\",\"emailEnabled\":false,\"inAppEnabled\":true,\"emailFrequency\":\"IMMEDIATE\"}]}"),
        400,
        "NOTIFICATION_MANDATORY_NOT_OPTIONAL");
    assertProblem(
        json(
            put(BASE + "/notification-preferences/me"),
            stub,
            "{\"types\":[{\"type\":\"ACCOUNT_LOCKED_ALERT\",\"emailEnabled\":true,\"inAppEnabled\":true,\"emailFrequency\":\"IMMEDIATE\"}]}"),
        400,
        "NOTIFICATION_CHANNEL_NOT_ALLOWED");
    assertProblem(
        json(
            put(BASE + "/notification-preferences/me"),
            stub,
            "{\"types\":[{\"type\":\"NO_SUCH_TYPE\",\"emailEnabled\":true,\"inAppEnabled\":true,\"emailFrequency\":\"IMMEDIATE\"}]}"),
        400,
        "NOTIFICATION_UNKNOWN_NOTIFICATION_TYPE");
    JsonNode after = body(call(get(BASE + "/notification-preferences/me"), stub));
    assertThat(typeRow(after, "JOB_SUSPENDED").path("emailEnabled").asBoolean()).isTrue();
    assertThat(typeRow(after, "NEW_MATCH").path("emailEnabled").asBoolean()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC15-A13 AC-BC15-14 SMS opt-in: 409 NOTIFICATION_MOBILE_NOT_CONFIRMED when BC-01 reports the mobile unconfirmed; 204 when it is confirmed, after which GET preferences shows smsOptIn true; 503 when the BC-01 lookup is down")
  void smsOptIn() throws Exception {
    JobSeekerId unconfirmed = newSeeker();
    contactsUpstream.put(accountOf(unconfirmed), "u@example.ps", true, MOBILE, false, Language.AR);
    JobSeekerId confirmed = givenSeeker();
    JobSeekerId noLookup = givenSeeker();

    assertProblem(
        json(
            put(BASE + "/notification-preferences/me/sms-opt-in"),
            seekerStub(unconfirmed),
            "{\"optIn\":true}"),
        409,
        "NOTIFICATION_MOBILE_NOT_CONFIRMED");
    assertThat(
            json(
                    put(BASE + "/notification-preferences/me/sms-opt-in"),
                    seekerStub(confirmed),
                    "{\"optIn\":true}")
                .getStatus())
        .isEqualTo(204);
    assertThat(
            body(call(get(BASE + "/notification-preferences/me"), seekerStub(confirmed)))
                .path("smsOptIn")
                .asBoolean())
        .isTrue();
    contactsUpstream.outage(true);
    assertThat(
            json(
                    put(BASE + "/notification-preferences/me/sms-opt-in"),
                    seekerStub(noLookup),
                    "{\"optIn\":true}")
                .getStatus())
        .isEqualTo(503);
  }

  // ------------------------------------------------------------------ admin

  @Test
  @DisplayName(
      "T-BC15-A19 AC-BC15-05 admin templates: GET one key lists its channel and language versions with allowedParams; PUT edits the EN email version of new-match (subject and body with {{jobTitle}}) and the AR version is unchanged; preview renders sample params and a missing param is 400 NOTIFICATION_TEMPLATE_PARAM_MISSING; a placeholder outside the allowed set is 400 NOTIFICATION_TEMPLATE_INVALID_PLACEHOLDER; an unknown key is 404 NOTIFICATION_TEMPLATE_NOT_FOUND")
  void adminTemplates() throws Exception {
    String admin = stubAdmin(true);
    String path = BASE + "/admin/notification-templates/new-match";

    JsonNode detail = body(call(get(path), admin));
    JsonNode versions = detail.path("versions");
    assertThat(versions).hasSize(4);
    assertThat(detail.path("allowedParams").toString()).contains("jobTitle").contains("matchScore");
    String originalEn = null;
    String originalEnSubject = null;
    String originalAr = null;
    for (JsonNode v : versions) {
      if (v.path("channel").asText().equals("EMAIL") && v.path("language").asText().equals("EN")) {
        originalEn = v.path("body").asText();
        originalEnSubject = v.path("subject").asText();
      }
      if (v.path("channel").asText().equals("EMAIL") && v.path("language").asText().equals("AR")) {
        originalAr = v.path("body").asText();
      }
    }
    assertThat(originalEn).isNotNull();
    assertThat(originalAr).isNotNull();
    try {
      MockHttpServletResponse edited =
          json(
              put(path + "/EMAIL/EN"),
              admin,
              "{\"subject\":\"New: {{jobTitle}}\",\"body\":\"Edited for {{jobTitle}}\"}");
      assertThat(edited.getStatus()).isEqualTo(200);
      assertThat(body(edited).path("body").asText()).isEqualTo("Edited for {{jobTitle}}");

      JsonNode after = body(call(get(path), admin));
      for (JsonNode v : after.path("versions")) {
        if (v.path("channel").asText().equals("EMAIL")
            && v.path("language").asText().equals("AR")) {
          assertThat(v.path("body").asText()).isEqualTo(originalAr);
        }
      }
      JsonNode preview =
          body(
              json(
                  post(path + "/EMAIL/EN/preview"),
                  admin,
                  "{\"params\":{\"jobTitle\":\"Welder\",\"matchScore\":\"80\"}}"));
      assertThat(preview.path("body").asText()).contains("Edited for Welder");
      assertThat(preview.path("subject").asText()).contains("New: Welder");
      assertProblem(
          json(post(path + "/EMAIL/EN/preview"), admin, "{\"params\":{}}"),
          400,
          "NOTIFICATION_TEMPLATE_PARAM_MISSING");
      assertProblem(
          json(put(path + "/EMAIL/EN"), admin, "{\"subject\":\"s\",\"body\":\"Hi {{nope}}\"}"),
          400,
          "NOTIFICATION_TEMPLATE_INVALID_PLACEHOLDER");
      assertProblem(
          call(get(BASE + "/admin/notification-templates/no-such-key"), admin),
          404,
          "NOTIFICATION_TEMPLATE_NOT_FOUND");
    } finally {
      json(
          put(path + "/EMAIL/EN"),
          admin,
          "{\"subject\":"
              + objectMapper.writeValueAsString(originalEnSubject)
              + ",\"body\":"
              + objectMapper.writeValueAsString(originalEn)
              + "}");
    }
  }

  @Test
  @DisplayName(
      "T-BC15-A20 AC-BC15-18 the admin delivery log lists a delivered welcome email of U (masked address, status DELIVERED, type, channel, attempts) as a kernel page, filters by recipient and status, and a range with from after to is 400 NOTIFICATION_INVALID_DATE_RANGE")
  void adminDeliveryLog() throws Exception {
    JobSeekerId seeker = seekerWithWelcome();
    UserAccountId user = accountOf(seeker);
    deliveryWorker.runOnce();
    String admin = stubAdmin(true);

    JsonNode page =
        body(
            call(
                get(
                    BASE
                        + "/admin/notification-deliveries?recipientId="
                        + user.value()
                        + "&status=DELIVERED&page=0&size=10"),
                admin));

    assertThat(page.path("totalItems").asLong()).isEqualTo(1);
    JsonNode row = page.path("items").get(0);
    assertThat(row.path("recipientId").asText()).isEqualTo(user.value().toString());
    assertThat(row.path("type").asText()).isEqualTo("SEEKER_WELCOME");
    assertThat(row.path("channel").asText()).isEqualTo("EMAIL");
    assertThat(row.path("status").asText()).isEqualTo("DELIVERED");
    assertThat(row.path("attempts").asInt()).isEqualTo(1);
    assertThat(row.path("maskedAddress").asText()).contains("***").isNotEqualTo(emailOf(user));
    assertProblem(
        call(
            get(
                BASE
                    + "/admin/notification-deliveries?from=2026-12-24T00:00:00Z&to=2026-12-23T00:00:00Z"),
            admin),
        400,
        "NOTIFICATION_INVALID_DATE_RANGE");
  }
}
