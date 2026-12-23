package org.jobsite.activitytracking.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.integration.support.ActivityTrackingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Package §12 REST endpoints with the real filter chain (stub security, Foundations §8.2; slice
 * plan rules 8 and 9): ADMIN only, 400 problem codes {@code ACTIVITY_TRACKING_INVALID_LIMIT /
 * INVALID_PERIOD / UNKNOWN_ACTIVITY_TYPE}. Records are seeded by SQL inside year windows no other
 * test uses.
 */
class RestEndpointsIT extends ActivityTrackingIntegrationTest {

  private static final String BASE = "/api/v1";

  private MockHttpServletResponse call(String url, String stub) throws Exception {
    var request = get(url);
    if (stub != null) {
      request = request.header(STUB_HEADER, stub);
    }
    return mvc.perform(request).andReturn().getResponse();
  }

  private void assertRoles(String url) throws Exception {
    assertProblem(call(url, null), 401, "COMMON_UNAUTHENTICATED");
    assertThat(call(url, seekerUser()).getStatus()).isEqualTo(403);
    assertThat(call(url, employerUser()).getStatus()).isEqualTo(403);
  }

  private void insertRun(Instant startedAt, String status, String countsJson, long total) {
    jdbc.sql(
            "INSERT INTO activity_tracking.purge_run (id, started_at, finished_at, status,"
                + " deleted_counts, total_deleted, error) VALUES (:id, :s, :f, :st,"
                + " CAST(:c AS jsonb), :t, :e)")
        .param("id", UUID.randomUUID())
        .param("s", Timestamp.from(startedAt))
        .param("f", Timestamp.from(startedAt.plusSeconds(30)))
        .param("st", status)
        .param("c", countsJson)
        .param("t", total)
        .param("e", status.equals("FAILED") ? "forced failure" : null)
        .update();
  }

  // ------------------------------------------------------------------ purge runs

  @Test
  @DisplayName(
      "AC-BC10-08 GET /activity-purge-runs as ADMIN: 200, an array of PurgeRunView {runId, startedAt, finishedAt, status, deletedCounts, totalDeleted}, newest first; ?limit=2 returns two; the default limit is 50")
  void purgeRuns() throws Exception {
    jdbc.sql("DELETE FROM activity_tracking.purge_run").update();
    Instant t = Instant.parse("2040-01-01T02:00:00Z");
    insertRun(t, "COMPLETED", "{\"JOB_VIEWED\": 5}", 5);
    insertRun(t.plus(Duration.ofDays(1)), "FAILED", "{}", 0);
    insertRun(t.plus(Duration.ofDays(2)), "COMPLETED", "{\"CANDIDATE_SEARCHED\": 2}", 2);

    MockHttpServletResponse all = call(BASE + "/activity-purge-runs", admin());

    assertThat(all.getStatus()).as(all.getContentAsString()).isEqualTo(200);
    JsonNode runs = body(all);
    assertThat(runs.isArray()).isTrue();
    assertThat(runs).hasSize(3);
    assertThat(runs.get(0).path("status").asText()).isEqualTo("COMPLETED");
    assertThat(Instant.parse(runs.get(0).path("startedAt").asText()))
        .isEqualTo(t.plus(Duration.ofDays(2)));
    assertThat(runs.get(0).path("deletedCounts").path("CANDIDATE_SEARCHED").asLong()).isEqualTo(2);
    assertThat(runs.get(0).path("totalDeleted").asLong()).isEqualTo(2);
    assertThat(runs.get(0).path("finishedAt").asText()).isNotBlank();
    assertThat(UUID.fromString(runs.get(0).path("runId").asText())).isNotNull();
    assertThat(runs.get(1).path("status").asText()).isEqualTo("FAILED");
    assertThat(runs.get(2).path("deletedCounts").path("JOB_VIEWED").asLong()).isEqualTo(5);

    assertThat(body(call(BASE + "/activity-purge-runs?limit=2", admin()))).hasSize(2);
    assertThat(call(BASE + "/activity-purge-runs?limit=500", admin()).getStatus()).isEqualTo(200);
  }

  @Test
  @DisplayName(
      "AC-BC10-08 R17 GET /activity-purge-runs: no user -> 401, JOB_SEEKER and EMPLOYER_OWNER -> 403; limit 0, -1 and 501 -> 400 ACTIVITY_TRACKING_INVALID_LIMIT")
  void purgeRunsAccessAndLimit() throws Exception {
    assertRoles(BASE + "/activity-purge-runs");

    for (String limit : List.of("0", "-1", "501")) {
      assertProblem(
          call(BASE + "/activity-purge-runs?limit=" + limit, admin()),
          400,
          "ACTIVITY_TRACKING_INVALID_LIMIT");
    }
  }

  // ------------------------------------------------------------------ retention rules

  @Test
  @DisplayName(
      "AC-BC10-06 GET /activity-retention-rules as ADMIN: one RetentionRuleView {activityType, retention, businessKept} per ActivityType (19); the 4 business types are businessKept with retention BUSINESS_KEPT; every other type shows an ISO-8601 retention of 365 days (jobsite.retention.activity-days) except JOB_VIEWED, overridden to 90 days")
  void retentionRules() throws Exception {
    MockHttpServletResponse response = call(BASE + "/activity-retention-rules", admin());

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    JsonNode rules = body(response);
    assertThat(rules).hasSize(ActivityType.values().length).hasSize(19);
    Map<String, JsonNode> byType = new HashMap<>();
    rules.forEach(r -> byType.put(r.path("activityType").asText(), r));
    assertThat(byType.keySet())
        .containsExactlyInAnyOrder(
            java.util.Arrays.stream(ActivityType.values()).map(Enum::name).toArray(String[]::new));
    List<String> business = new ArrayList<>();
    byType.forEach((type, rule) -> {
      if (rule.path("businessKept").asBoolean()) {
        business.add(type);
        assertThat(rule.path("retention").asText()).isEqualTo("BUSINESS_KEPT");
      } else {
        Duration expected = type.equals("JOB_VIEWED") ? Duration.ofDays(90) : Duration.ofDays(365);
        assertThat(Duration.parse(rule.path("retention").asText())).as(type).isEqualTo(expected);
      }
    });
    assertThat(business)
        .containsExactlyInAnyOrder(
            "JOB_PUBLISHED", "MATCH_GENERATED", "JOB_APPLIED", "CANDIDATE_HIRED");
  }

  @Test
  @DisplayName("AC-BC10-06 R17 GET /activity-retention-rules: no user -> 401, non-ADMIN -> 403")
  void retentionRulesAccess() throws Exception {
    assertRoles(BASE + "/activity-retention-rules");
  }

  // ------------------------------------------------------------------ reports

  @Test
  @DisplayName(
      "T-BC10-A11 GET /activity-reports/counts?activityType=JOB_VIEWED&from=&to= as ADMIN: 200 {activityType, from, to, count} counting only the type inside the period (SQL over the partitioned table)")
  void counts() throws Exception {
    Instant from = Instant.parse("2041-03-01T00:00:00Z");
    Instant to = Instant.parse("2041-03-31T23:59:59Z");
    jdbc.sql(
            "DELETE FROM activity_tracking.activity_record WHERE occurred_at >= :a AND"
                + " occurred_at < :b")
        .param("a", Timestamp.from(Instant.parse("2041-01-01T00:00:00Z")))
        .param("b", Timestamp.from(Instant.parse("2042-01-01T00:00:00Z")))
        .update();
    for (int i = 0; i < 3; i++) {
      insertRecord("JOB_VIEWED", from.plus(Duration.ofDays(2 + i)));
    }
    insertRecord("JOB_VIEWED", Instant.parse("2041-05-02T00:00:00Z"));
    insertRecord("JOB_VIEWED", Instant.parse("2041-02-02T00:00:00Z"));
    insertRecord("JOB_SAVED", from.plus(Duration.ofDays(4)));

    MockHttpServletResponse response =
        call(
            BASE + "/activity-reports/counts?activityType=JOB_VIEWED&from=" + from + "&to=" + to,
            admin());

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    JsonNode json = body(response);
    assertThat(json.path("activityType").asText()).isEqualTo("JOB_VIEWED");
    assertThat(Instant.parse(json.path("from").asText())).isEqualTo(from);
    assertThat(Instant.parse(json.path("to").asText())).isEqualTo(to);
    assertThat(json.path("count").asLong()).isEqualTo(3);
    assertThat(
            body(call(
                    BASE
                        + "/activity-reports/counts?activityType=JOB_SAVED&from="
                        + from
                        + "&to="
                        + to,
                    admin()))
                .path("count")
                .asLong())
        .isEqualTo(1);
    assertThat(reportReader.countByType("JOB_VIEWED", from, to)).isEqualTo(3);
  }

  @Test
  @DisplayName(
      "AC-BC10-08 GET /activity-reports/counts: from after to -> 400 ACTIVITY_TRACKING_INVALID_PERIOD; an unknown activityType -> 400 ACTIVITY_TRACKING_UNKNOWN_ACTIVITY_TYPE; no user -> 401; non-ADMIN -> 403")
  void countsErrors() throws Exception {
    String period = "&from=2041-03-02T00:00:00Z&to=2041-03-01T00:00:00Z";
    assertProblem(
        call(BASE + "/activity-reports/counts?activityType=JOB_VIEWED" + period, admin()),
        400,
        "ACTIVITY_TRACKING_INVALID_PERIOD");
    assertProblem(
        call(
            BASE
                + "/activity-reports/counts?activityType=NOT_A_TYPE&from=2041-03-01T00:00:00Z"
                + "&to=2041-03-02T00:00:00Z",
            admin()),
        400,
        "ACTIVITY_TRACKING_UNKNOWN_ACTIVITY_TYPE");
    assertRoles(
        BASE
            + "/activity-reports/counts?activityType=JOB_VIEWED&from=2041-03-01T00:00:00Z"
            + "&to=2041-03-02T00:00:00Z");
  }

  @Test
  @DisplayName(
      "T-BC10-A11 GET /activity-reports/top-searches?from=&to=&limit=: 200 TopSearch[] {normalizedQuery, count} ordered by count descending, grouped over details->>'keywords' of JOB_SEARCHED rows of the period (3 x nurse, 1 x driver); limit=1 keeps the first; the default limit is 10")
  void topSearches() throws Exception {
    Instant from = Instant.parse("2042-03-01T00:00:00Z");
    Instant to = Instant.parse("2042-03-31T23:59:59Z");
    jdbc.sql(
            "DELETE FROM activity_tracking.activity_record WHERE occurred_at >= :a AND"
                + " occurred_at < :b")
        .param("a", Timestamp.from(Instant.parse("2042-01-01T00:00:00Z")))
        .param("b", Timestamp.from(Instant.parse("2043-01-01T00:00:00Z")))
        .update();
    for (int i = 0; i < 3; i++) {
      insertRecord(
          "JOB_SEARCHED",
          "SEEKER",
          newId(),
          from.plus(Duration.ofDays(i + 1)),
          "{\"keywords\":\"nurse\"}");
    }
    insertRecord(
        "JOB_SEARCHED", "GUEST", null, from.plus(Duration.ofDays(5)), "{\"keywords\":\"driver\"}");
    insertRecord(
        "JOB_SEARCHED",
        "SEEKER",
        newId(),
        from.plus(Duration.ofDays(6)),
        "{\"resultCount\":\"2\"}");
    insertRecord(
        "JOB_SEARCHED",
        "SEEKER",
        newId(),
        Instant.parse("2042-06-01T00:00:00Z"),
        "{\"keywords\":\"nurse\"}");

    MockHttpServletResponse response =
        call(BASE + "/activity-reports/top-searches?from=" + from + "&to=" + to, admin());

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    JsonNode top = body(response);
    assertThat(top).hasSize(2);
    assertThat(top.get(0).path("normalizedQuery").asText()).isEqualTo("nurse");
    assertThat(top.get(0).path("count").asLong()).isEqualTo(3);
    assertThat(top.get(1).path("normalizedQuery").asText()).isEqualTo("driver");
    assertThat(top.get(1).path("count").asLong()).isEqualTo(1);
    assertThat(
            body(
                call(
                    BASE + "/activity-reports/top-searches?from=" + from + "&to=" + to + "&limit=1",
                    admin())))
        .hasSize(1);
    assertThat(reportReader.topSearches(from, to, 10)).hasSize(2);
  }

  @Test
  @DisplayName(
      "AC-BC10-08 GET /activity-reports/top-searches: from after to -> 400 ACTIVITY_TRACKING_INVALID_PERIOD; limit 0 -> 400; no user -> 401; non-ADMIN -> 403")
  void topSearchesErrors() throws Exception {
    assertProblem(
        call(
            BASE
                + "/activity-reports/top-searches?from=2042-03-02T00:00:00Z&to=2042-03-01T00:00:00Z",
            admin()),
        400,
        "ACTIVITY_TRACKING_INVALID_PERIOD");
    assertThat(
            call(
                    BASE
                        + "/activity-reports/top-searches?from=2042-03-01T00:00:00Z"
                        + "&to=2042-03-02T00:00:00Z&limit=0",
                    admin())
                .getStatus())
        .isEqualTo(400);
    assertRoles(
        BASE + "/activity-reports/top-searches?from=2042-03-01T00:00:00Z&to=2042-03-02T00:00:00Z");
  }
}
