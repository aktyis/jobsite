package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.jobsite.activitytracking.contracts.api.ActivityReportReader;
import org.jobsite.activitytracking.contracts.api.PurgeRunReader;
import org.jobsite.activitytracking.contracts.api.PurgeRunView;
import org.jobsite.activitytracking.contracts.api.TopSearch;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.jobsite.backoffice.integration.support.ScriptedOwners;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Reports on the wire: T-BC14-I07 (CSV), T-BC14-I11 (503), the JSON form, 406, and the purge-run
 * view (A37).
 */
class ReportsIT extends BackOfficeIntegrationTest {

  private static final String RANGE = "from=2026-11-01T00:00:00Z&to=2026-12-01T00:00:00Z";

  private MockHttpServletResponse report(UUID admin, String type, String query, String accept)
      throws Exception {
    return mvc.perform(
            get("/api/v1/admin/reports/" + type + "?" + query)
                .header(STUB_HEADER, admin(admin))
                .accept(accept))
        .andReturn()
        .getResponse();
  }

  @Test
  @DisplayName(
      "T-BC14-I07 AC-BC14-22 GET /reports/REGISTRATIONS with Accept text/csv: content type text/csv, Content-Disposition attachment, a UTF-8 byte order mark, then a header row and one data row per registration type with its count; the download is audited once as DOWNLOAD_REPORT")
  void registrationsAsCsv() throws Exception {
    UUID admin = UUID.randomUUID();
    owners.on(
        ActivityReportReader.class,
        "countByType",
        a -> "SEEKER_REGISTERED".equals(a[0]) ? 12L : 5L);

    MockHttpServletResponse response = report(admin, "REGISTRATIONS", RANGE, "text/csv");

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    assertThat(response.getContentType()).startsWith("text/csv");
    assertThat(response.getHeader("Content-Disposition"))
        .startsWith("attachment")
        .contains("REGISTRATIONS");
    byte[] bytes = response.getContentAsByteArray();
    assertThat(bytes).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
    List<String> lines =
        new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8).lines().toList();
    assertThat(lines).hasSize(3);
    assertThat(lines.get(0).split(",")).hasSize(2);
    assertThat(lines.get(1)).isEqualTo("SEEKER_REGISTERED,12");
    assertThat(lines.get(2)).isEqualTo("EMPLOYER_REGISTERED,5");
    assertThat(
            count(
                "SELECT count(*) FROM back_office.admin_audit_entry WHERE admin_id = ? AND action = 'DOWNLOAD_REPORT' AND target_id = 'REGISTRATIONS'",
                admin))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC14-I07 RFC 4180 a cell with a comma, a double quote or a line break is quoted and the quote doubled; Arabic text survives in UTF-8; rows end with CRLF")
  void csvQuoting() throws Exception {
    UUID admin = UUID.randomUUID();
    owners.on(
        ActivityReportReader.class,
        "topSearches",
        a ->
            List.of(
                new TopSearch("nurse, \"night\" shift", 40),
                new TopSearch("\u0645\u0645\u0631\u0636", 25)));

    MockHttpServletResponse response = report(admin, "TOP_SEARCHES", RANGE, "text/csv");

    String text =
        new String(
            response.getContentAsByteArray(),
            3,
            response.getContentAsByteArray().length - 3,
            StandardCharsets.UTF_8);
    assertThat(text).contains("\"nurse, \"\"night\"\" shift\",40");
    assertThat(text).contains("\u0645\u0645\u0631\u0636,25");
    assertThat(text).contains("\r\n");
  }

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-21 with Accept application/json the same report is a ReportTableResponse {columns, rows}; an Accept the endpoint cannot produce is 406; from after to is 400 BACK_OFFICE_INVALID_DATE_RANGE")
  void jsonAndNegotiation() throws Exception {
    UUID admin = UUID.randomUUID();
    owners.on(ActivityReportReader.class, "countByType", a -> 3L);

    MockHttpServletResponse json =
        report(admin, "JOB_INTERACTIONS", RANGE, MediaType.APPLICATION_JSON_VALUE);
    MockHttpServletResponse xml =
        report(admin, "JOB_INTERACTIONS", RANGE, MediaType.APPLICATION_XML_VALUE);
    MockHttpServletResponse inverted =
        report(
            admin,
            "JOB_INTERACTIONS",
            "from=2026-12-01T00:00:00Z&to=2026-11-01T00:00:00Z",
            MediaType.APPLICATION_JSON_VALUE);

    assertThat(json.getStatus()).isEqualTo(200);
    JsonNode table = body(json);
    assertThat(table.path("columns")).hasSize(2);
    assertThat(table.path("rows")).hasSize(3);
    assertThat(table.path("rows").get(0).get(0).asText()).isEqualTo("JOB_VIEWED");
    assertThat(table.path("rows").get(0).get(1).asText()).isEqualTo("3");
    assertThat(xml.getStatus()).isEqualTo(406);
    assertProblem(inverted, 400, "BACK_OFFICE_INVALID_DATE_RANGE");
  }

  @Test
  @DisplayName(
      "T-BC14-I11 AC-BC14-21 G-XQ-10 GET /reports/POSTINGS_BY_SECTOR is 503 problem+json BACK_OFFICE_REPORT_NOT_AVAILABLE for CSV and JSON alike; no audit row is written for it; the same for POSTINGS_BY_INDUSTRY and SYSTEM_METRICS")
  void reportWithoutASource() throws Exception {
    UUID admin = UUID.randomUUID();

    for (String type : List.of("POSTINGS_BY_SECTOR", "POSTINGS_BY_INDUSTRY", "SYSTEM_METRICS")) {
      assertProblem(
          report(admin, type, RANGE, "text/csv"), 503, "BACK_OFFICE_REPORT_NOT_AVAILABLE");
      assertProblem(
          report(admin, type, RANGE, "application/json"), 503, "BACK_OFFICE_REPORT_NOT_AVAILABLE");
    }

    assertThat(auditRowsOf(admin)).isZero();
    assertThat(owners.allCalls()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-I07 an unknown report type is a client error and a BC-10 outage (an exception of the owner) is 503 BACK_OFFICE_UPSTREAM_UNAVAILABLE with no audit row")
  void unknownTypeAndOutage() throws Exception {
    UUID admin = UUID.randomUUID();
    owners.on(
        ActivityReportReader.class,
        "countByType",
        a -> {
          throw new IllegalStateException("BC-10 down");
        });

    MockHttpServletResponse unknown = report(admin, "NO_SUCH_REPORT", RANGE, "application/json");
    MockHttpServletResponse outage = report(admin, "REGISTRATIONS", RANGE, "application/json");

    assertThat(unknown.getStatus()).isBetween(400, 499);
    assertProblem(outage, 503, "BACK_OFFICE_UPSTREAM_UNAVAILABLE");
    assertThat(auditRowsOf(admin)).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A37 AC-BC14-29 GET /compliance/purge-runs?limit=10 returns the runs BC-10 reports with their status and counts; limit reaches BC-10 unchanged; a BC-10 outage is 503")
  void purgeRuns() throws Exception {
    UUID admin = UUID.randomUUID();
    PurgeRunView run = (PurgeRunView) ScriptedOwners.defaultOf(PurgeRunView.class, 0);
    owners.on(PurgeRunReader.class, "recentRuns", a -> List.of(run, run));

    MockHttpServletResponse response =
        mvc.perform(
                get("/api/v1/admin/compliance/purge-runs?limit=10")
                    .header(STUB_HEADER, admin(admin)))
            .andReturn()
            .getResponse();

    assertThat(response.getStatus()).isEqualTo(200);
    JsonNode runs = body(response);
    assertThat(runs).hasSize(2);
    assertThat(runs.get(0).path("status").asText()).isNotBlank();
    assertThat(owners.calls(PurgeRunReader.class, "recentRuns").get(0).args()).containsExactly(10);
    assertThat(auditRowsOf(admin)).isZero();

    owners.on(
        PurgeRunReader.class,
        "recentRuns",
        a -> {
          throw new IllegalStateException("BC-10 down");
        });
    assertProblem(
        mvc.perform(
                get("/api/v1/admin/compliance/purge-runs?limit=10")
                    .header(STUB_HEADER, admin(admin)))
            .andReturn()
            .getResponse(),
        503,
        "BACK_OFFICE_UPSTREAM_UNAVAILABLE");
  }
}
