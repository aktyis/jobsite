package org.jobsite.identityaccess.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.application.query.SearchAccessLog;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.integration.support.IdentityAccessIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Slice S7 — access log search and permission-denial logging (T-BC01-I07, I08; AC-21, 22;
 * Q-BC01-P04).
 */
class AccessLogIT extends IdentityAccessIntegrationTest {

  private static final String ADMIN_HEADER =
      TestActors.ADMIN_ACCOUNT.value() + ";roles=ADMIN;mfa=true";

  /** Seeds {@code n} rows for {@code user}, one per minute ending at {@code end}, by SQL. */
  private void seed(UUID user, int n, Instant end, String ip) {
    jdbc.sql(
            "INSERT INTO identity_access.access_log_entry (entry_id, occurred_at, event_type, user_account_id,"
                + " source_ip, outcome)"
                + " SELECT gen_random_uuid(), CAST(:end AS timestamptz) - make_interval(mins => g), CASE WHEN g % 3 = 0 THEN"
                + " 'LOGIN_FAILED' ELSE 'LOGIN_SUCCEEDED' END, :user, CAST(:ip AS inet),"
                + " CASE WHEN g % 3 = 0 THEN 'FAILURE' ELSE 'SUCCESS' END"
                + " FROM generate_series(0, :n - 1) AS g")
        .param("end", Timestamp.from(end))
        .param("user", user)
        .param("ip", ip)
        .param("n", n)
        .update();
  }

  @Test
  @DisplayName(
      "T-BC01-I07 AC-BC01-22 SearchAccessLog by userAccountId + time range over 1,000 rows returns the right page, newest first, and the query can use ix_access_user_time")
  void searchByUserAndRange() {
    Instant end = clock.instant().truncatedTo(ChronoUnit.MINUTES);
    UUID target = UUID.randomUUID();
    UUID other = UUID.randomUUID();
    seed(target, 600, end, "198.51.100.10");
    seed(other, 400, end, "198.51.100.11");
    Instant from = end.minus(Duration.ofMinutes(299));
    Instant to = end.plusSeconds(1);

    Result<Page<AccessLogEntryView>> page =
        queryBus.ask(new SearchAccessLog(new UserAccountId(target), null, from, to, null, 1, 50));

    assertThat(page.isSuccess()).as("search -> %s", describe(page)).isTrue();
    Page<AccessLogEntryView> p = page.value();
    assertThat(p.totalItems()).isEqualTo(300);
    assertThat(p.items()).hasSize(50);
    assertThat(p.items())
        .allSatisfy(e -> {
          assertThat(e.userAccountId().value()).isEqualTo(target);
          assertThat(e.occurredAt()).isBetween(from, to);
        });
    assertThat(p.items().get(0).occurredAt()).isEqualTo(end.minus(Duration.ofMinutes(50)));
    assertThat(p.items())
        .extracting(AccessLogEntryView::occurredAt)
        .isSortedAccordingTo(java.util.Comparator.reverseOrder());

    String plan =
        new TransactionTemplate(transactions)
            .execute(s -> {
              jdbc.sql("ANALYZE identity_access.access_log_entry").update();
              jdbc.sql("SET LOCAL enable_seqscan = off").update();
              return String.join(
                  "\n",
                  jdbc.sql(
                          "EXPLAIN SELECT * FROM identity_access.access_log_entry WHERE user_account_id = :u"
                              + " AND occurred_at >= :f AND occurred_at < :t ORDER BY occurred_at DESC LIMIT 50")
                      .param("u", target)
                      .param("f", Timestamp.from(from))
                      .param("t", Timestamp.from(to))
                      .query(String.class)
                      .list());
            });
    List<String> userTimeIndexes =
        jdbc.sql(
                "SELECT c.relname FROM pg_class c WHERE c.oid IN ("
                    + " SELECT 'identity_access.ix_access_user_time'::regclass"
                    + " UNION SELECT i.inhrelid FROM pg_inherits i"
                    + " WHERE i.inhparent = 'identity_access.ix_access_user_time'::regclass)")
            .query(String.class)
            .list();
    assertThat(userTimeIndexes).anySatisfy(name -> assertThat(plan).contains(name));
  }

  @Test
  @DisplayName("AC-BC01-22 SearchAccessLog filters by event type and source IP")
  void searchByTypeAndIp() {
    Instant end = clock.instant().truncatedTo(ChronoUnit.MINUTES);
    UUID user = UUID.randomUUID();
    seed(user, 30, end, "198.51.100.20");

    Result<Page<AccessLogEntryView>> failed =
        queryBus.ask(
            new SearchAccessLog(
                new UserAccountId(user),
                AccessEventType.LOGIN_FAILED,
                end.minus(Duration.ofHours(1)),
                end.plusSeconds(1),
                "198.51.100.20",
                0,
                100));
    Result<Page<AccessLogEntryView>> otherIp =
        queryBus.ask(
            new SearchAccessLog(
                new UserAccountId(user),
                null,
                end.minus(Duration.ofHours(1)),
                end.plusSeconds(1),
                "198.51.100.99",
                0,
                100));

    assertThat(failed.value().totalItems()).isEqualTo(10);
    assertThat(failed.value().items())
        .allSatisfy(e -> {
          assertThat(e.eventType()).isEqualTo("LOGIN_FAILED");
          assertThat(e.sourceIp()).isEqualTo("198.51.100.20");
        });
    assertThat(otherIp.value().totalItems()).isZero();
  }

  @Test
  @DisplayName(
      "AC-BC01-22 §12 GET /admin/access-log-entries as ADMIN with MFA: 200 page; from after to or size 0 → 400 IDENTITY_ACCESS_INVALID_QUERY")
  void restSearch() throws Exception {
    Instant end = clock.instant().truncatedTo(ChronoUnit.MINUTES);
    UUID user = UUID.randomUUID();
    seed(user, 5, end, "198.51.100.30");
    String range = "&from=" + end.minus(Duration.ofHours(1)) + "&to=" + end.plusSeconds(1);

    MvcResult ok =
        mvc.perform(
                get("/api/v1/admin/access-log-entries?userAccountId="
                        + user
                        + range
                        + "&page=0&size=20")
                    .header(STUB_HEADER, ADMIN_HEADER))
            .andReturn();
    assertThat(ok.getResponse().getStatus())
        .as(ok.getResponse().getContentAsString())
        .isEqualTo(200);
    Map<String, Object> page = body(ok);
    assertThat(((Number) page.get("totalItems")).intValue()).isEqualTo(5);
    assertThat((List<?>) page.get("items")).hasSize(5);

    MvcResult reversed =
        mvc.perform(
                get("/api/v1/admin/access-log-entries?from="
                        + end
                        + "&to="
                        + end.minus(Duration.ofHours(1))
                        + "&page=0&size=20")
                    .header(STUB_HEADER, ADMIN_HEADER))
            .andReturn();
    assertThat(reversed.getResponse().getStatus()).isEqualTo(400);
    assertThat(body(reversed).get("code")).isEqualTo("IDENTITY_ACCESS_INVALID_QUERY");
    MvcResult sizeZero =
        mvc.perform(
                get("/api/v1/admin/access-log-entries?userAccountId="
                        + user
                        + range
                        + "&page=0&size=0")
                    .header(STUB_HEADER, ADMIN_HEADER))
            .andReturn();
    assertThat(sizeZero.getResponse().getStatus()).isEqualTo(400);
    assertThat(body(sizeZero).get("code")).isEqualTo("IDENTITY_ACCESS_INVALID_QUERY");
  }

  @Test
  @DisplayName(
      "T-BC01-I08 AC-BC01-21 AC-BC01-22 a non-ADMIN calling GET /admin/access-log-entries gets 403 COMMON_FORBIDDEN and a PERMISSION_DENIED row is written for that user; ADMIN without MFA gets 403 COMMON_MFA_REQUIRED and a PERMISSION_DENIED row is written for the admin too (G-W1-BC01-I08-I11)")
  void permissionDenied() throws Exception {
    Login seeker = givenActiveSeeker();
    Instant end = clock.instant().plusSeconds(60);
    String range = "?from=" + end.minus(Duration.ofHours(1)) + "&to=" + end + "&page=0&size=20";

    MvcResult forbidden =
        mvc.perform(
                get("/api/v1/admin/access-log-entries" + range)
                    .header(STUB_HEADER, seeker.id().value() + ";roles=JOB_SEEKER")
                    .with(r -> {
                      r.setRemoteAddr("192.0.2.44");
                      return r;
                    }))
            .andReturn();
    // the admin account is shared by every test: count its denial rows from this source IP only
    String noMfaIp = "198.51.100.45";
    long adminDenialsBefore = adminDenialsFrom(noMfaIp);
    MvcResult noMfa =
        mvc.perform(
                get("/api/v1/admin/access-log-entries" + range)
                    .header(
                        STUB_HEADER, TestActors.ADMIN_ACCOUNT.value() + ";roles=ADMIN;mfa=false")
                    .with(r -> {
                      r.setRemoteAddr(noMfaIp);
                      return r;
                    }))
            .andReturn();

    assertThat(forbidden.getResponse().getStatus()).isEqualTo(403);
    assertThat(body(forbidden).get("code")).isEqualTo("COMMON_FORBIDDEN");
    assertThat(noMfa.getResponse().getStatus()).isEqualTo(403);
    assertThat(body(noMfa).get("code")).isEqualTo("COMMON_MFA_REQUIRED");
    await(Duration.ofSeconds(5))
        .until(() ->
            count(
                    "SELECT count(*) FROM identity_access.access_log_entry WHERE user_account_id = ?"
                        + " AND event_type = 'PERMISSION_DENIED'",
                    seeker.id().value())
                == 1);
    Map<String, Object> row =
        jdbc.sql(
                "SELECT occurred_at, host(source_ip) AS ip, outcome FROM identity_access.access_log_entry"
                    + " WHERE user_account_id = :u AND event_type = 'PERMISSION_DENIED'")
            .param("u", seeker.id().value())
            .query()
            .singleRow();
    assertThat(row.get("occurred_at")).isNotNull();
    assertThat(row.get("ip")).isEqualTo("192.0.2.44");
    assertThat(row.get("outcome")).isEqualTo("FAILURE");
    // COMMON_MFA_REQUIRED is a permission denial too (AC-BC01-22): one row for the admin
    await(Duration.ofSeconds(5)).until(() -> adminDenialsFrom(noMfaIp) == adminDenialsBefore + 1);
    Map<String, Object> adminRow =
        jdbc.sql(
                "SELECT outcome, detail_code FROM identity_access.access_log_entry"
                    + " WHERE user_account_id = :u AND event_type = 'PERMISSION_DENIED'"
                    + " AND host(source_ip) = :ip ORDER BY occurred_at DESC LIMIT 1")
            .param("u", TestActors.ADMIN_ACCOUNT.value())
            .param("ip", noMfaIp)
            .query()
            .singleRow();
    assertThat(adminRow.get("outcome")).isEqualTo("FAILURE");
    // Q-BC01-P04: the detail is the error code of the refusal
    assertThat(adminRow.get("detail_code")).isEqualTo("COMMON_MFA_REQUIRED");
  }

  private long adminDenialsFrom(String ip) {
    return jdbc.sql(
            "SELECT count(*) FROM identity_access.access_log_entry WHERE user_account_id = :u"
                + " AND event_type = 'PERMISSION_DENIED' AND host(source_ip) = :ip")
        .param("u", TestActors.ADMIN_ACCOUNT.value())
        .param("ip", ip)
        .query(Long.class)
        .single();
  }

  @Test
  @DisplayName(
      "AC-BC01-21 a REST login success and failure each write an access log row with time, user and source IP")
  void loginRowsWritten() throws Exception {
    Login login = givenActiveSeeker();

    logIn(login.email(), PASSWORD);
    logIn(login.email(), "Wrong0ne");

    List<Map<String, Object>> rows =
        jdbc.sql(
                "SELECT event_type, occurred_at, source_ip FROM identity_access.access_log_entry"
                    + " WHERE user_account_id = :u AND event_type IN ('LOGIN_SUCCEEDED', 'LOGIN_FAILED')")
            .param("u", login.id().value())
            .query()
            .listOfRows();
    assertThat(rows)
        .extracting(r -> r.get("event_type"))
        .containsExactlyInAnyOrder("LOGIN_SUCCEEDED", "LOGIN_FAILED");
    assertThat(rows)
        .allSatisfy(r -> {
          assertThat(r.get("occurred_at")).isNotNull();
          assertThat(r.get("source_ip")).isNotNull();
        });
  }
}
