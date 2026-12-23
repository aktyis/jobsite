package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertEntry;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Instant;
import java.util.List;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.Codes;
import org.jobsite.backoffice.application.command.GenerateAdminReport;
import org.jobsite.backoffice.application.query.ListPurgeRuns;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminReportType;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.GroupCount;
import org.jobsite.backoffice.domain.model.PostingGrouping;
import org.jobsite.backoffice.domain.model.PurgeRunRow;
import org.jobsite.backoffice.domain.model.ReportTable;
import org.jobsite.backoffice.domain.model.TopSearchRow;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S8: reports and the purge-run compliance view (US-58, US-81 AC3): T-BC14-A22, A37.
 *
 * <p>Report table shape (the package fixes the sources, not the layout; pinned here, TS note): two
 * columns, one row per label, the label first and the count (decimal string) last. Labels are the
 * activity type name (REGISTRATIONS, JOB_INTERACTIONS), the search text (TOP_SEARCHES) or the group
 * code (POSTINGS_BY_*).
 */
class ReportsAcceptanceTest {

  private static final Instant FROM = Instant.parse("2026-11-01T00:00:00Z");
  private static final Instant TO = Instant.parse("2026-12-01T00:00:00Z");

  private BackOfficeHarness h;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
  }

  private Result<ReportTable> report(AdminReportType type) {
    return h.bus.send(new GenerateAdminReport(type, FROM, TO, h.admin));
  }

  private static List<List<String>> rows(ReportTable t) {
    return t.rows();
  }

  // ------------------------------------------------------------------ A22

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-21 AC-BC14-22 REGISTRATIONS for the range: BC-10 is asked for SEEKER_REGISTERED and EMPLOYER_REGISTERED with this from and to; one row per type with its count")
  void registrations() {
    h.activityReports.count("SEEKER_REGISTERED", 12);
    h.activityReports.count("EMPLOYER_REGISTERED", 5);

    ReportTable table = assertSuccess(report(AdminReportType.REGISTRATIONS));

    assertThat(table.columns()).hasSize(2);
    assertThat(rows(table))
        .containsExactly(List.of("SEEKER_REGISTERED", "12"), List.of("EMPLOYER_REGISTERED", "5"));
    assertThat(h.calls.of("activityReports.countByType")).hasSize(2);
    assertThat(h.calls.of("activityReports.countByType").get(0).args())
        .containsExactly("SEEKER_REGISTERED", FROM, TO);
    assertThat(h.calls.of("activityReports.countByType").get(1).args())
        .containsExactly("EMPLOYER_REGISTERED", FROM, TO);
  }

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-21 JOB_INTERACTIONS: one row each for JOB_VIEWED, JOB_SAVED and JOB_APPLIED")
  void jobInteractions() {
    h.activityReports.count("JOB_VIEWED", 100);
    h.activityReports.count("JOB_SAVED", 30);
    h.activityReports.count("JOB_APPLIED", 8);

    ReportTable table = assertSuccess(report(AdminReportType.JOB_INTERACTIONS));

    assertThat(rows(table))
        .containsExactly(
            List.of("JOB_VIEWED", "100"), List.of("JOB_SAVED", "30"), List.of("JOB_APPLIED", "8"));
  }

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-21 TOP_SEARCHES: topSearches(from, to, 50) of BC-10, one row per search in the order BC-10 returns them")
  void topSearches() {
    h.activityReports.topSearches(
        List.of(new TopSearchRow("nurse", 40), new TopSearchRow("driver", 25)));

    ReportTable table = assertSuccess(report(AdminReportType.TOP_SEARCHES));

    assertThat(rows(table)).containsExactly(List.of("nurse", "40"), List.of("driver", "25"));
    assertThat(h.calls.of("activityReports.topSearches").get(0).args())
        .containsExactly(FROM, TO, 50);
  }

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-21 POSTINGS_BY_REGION: BC-07 countPublished(REGION, from, to) = [WEST_BANK 10, GAZA 4] gives exactly two rows")
  void postingsByRegion() {
    h.postingStatistics.groups(
        PostingGrouping.REGION, new GroupCount("WEST_BANK", 10), new GroupCount("GAZA", 4));

    ReportTable table = assertSuccess(report(AdminReportType.POSTINGS_BY_REGION));

    assertThat(rows(table)).containsExactly(List.of("WEST_BANK", "10"), List.of("GAZA", "4"));
    assertThat(h.calls.of("postingStatistics.countPublished").get(0).args())
        .containsExactly(PostingGrouping.REGION, FROM, TO);
  }

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-21 every BC-07 backed report asks for its own grouping: GOVERNORATE, OCCUPATION, CONTRACT_TYPE and SOURCE (= POSTING_SOURCE)")
  void groupingOfEachPostingsReport() {
    assertSuccess(report(AdminReportType.POSTINGS_BY_GOVERNORATE));
    assertSuccess(report(AdminReportType.POSTINGS_BY_OCCUPATION));
    assertSuccess(report(AdminReportType.POSTINGS_BY_CONTRACT_TYPE));
    assertSuccess(report(AdminReportType.POSTINGS_BY_SOURCE));

    assertThat(h.calls.of("postingStatistics.countPublished"))
        .extracting(c -> c.arg(0))
        .containsExactly(
            PostingGrouping.GOVERNORATE,
            PostingGrouping.OCCUPATION,
            PostingGrouping.CONTRACT_TYPE,
            PostingGrouping.POSTING_SOURCE);
  }

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-21 INV-BC14-09 a generated report is audited once as DOWNLOAD_REPORT (target REPORT, the report type) with one #38; the report content is not in the audit entry")
  void generatedReportIsAudited() {
    h.postingStatistics.groups(PostingGrouping.REGION, new GroupCount("WEST_BANK", 10));

    assertSuccess(report(AdminReportType.POSTINGS_BY_REGION));

    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.DOWNLOAD_REPORT,
        AuditTargetType.REPORT,
        "POSTINGS_BY_REGION",
        ActionOutcome.ACCEPTED);
    assertThat(entry.reason()).isNull();
    assertThat(entry.before()).isNull();
    assertThat(entry.after()).isNull();
    assertThat(h.recorded()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-21 G-XQ-10 POSTINGS_BY_SECTOR, POSTINGS_BY_INDUSTRY and SYSTEM_METRICS have no source: BACK_OFFICE_REPORT_NOT_AVAILABLE (UNAVAILABLE, HTTP 503); no owner is called, nothing is audited, no #38")
  void reportsWithoutASource() {
    for (AdminReportType type :
        List.of(
            AdminReportType.POSTINGS_BY_SECTOR,
            AdminReportType.POSTINGS_BY_INDUSTRY,
            AdminReportType.SYSTEM_METRICS)) {
      assertFailure(report(type), Codes.REPORT_NOT_AVAILABLE, ErrorKind.UNAVAILABLE);
    }

    assertThat(h.calls.size()).isZero();
    assertThat(h.audit.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-22 a range needs from < to: from equal to and from after to are BACK_OFFICE_INVALID_DATE_RANGE (VALIDATION) before any owner call; nothing is audited")
  void dateRangeIsValidated() {
    assertFailure(
        h.bus.send(new GenerateAdminReport(AdminReportType.REGISTRATIONS, TO, FROM, h.admin)),
        Codes.INVALID_DATE_RANGE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(new GenerateAdminReport(AdminReportType.REGISTRATIONS, FROM, FROM, h.admin)),
        Codes.INVALID_DATE_RANGE,
        ErrorKind.VALIDATION);

    assertThat(h.calls.size()).isZero();
    assertThat(h.audit.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-21 a source outage is BACK_OFFICE_UPSTREAM_UNAVAILABLE (UNAVAILABLE) for BC-10 and for BC-07 reports; no DOWNLOAD_REPORT entry is written for a report that was not generated")
  void sourceOutage() {
    h.activityReports.failing(
        "countByType", Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Down."));
    h.postingStatistics.failing(
        "countPublished", Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Down."));

    assertFailure(
        report(AdminReportType.REGISTRATIONS), Codes.UPSTREAM_UNAVAILABLE, ErrorKind.UNAVAILABLE);
    assertFailure(
        report(AdminReportType.POSTINGS_BY_REGION),
        Codes.UPSTREAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);

    assertThat(h.audit.byAction(AdminAction.DOWNLOAD_REPORT)).isEmpty();
    assertThat(h.recorded()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A22 AC-BC14-23 only an ADMIN generates reports: an officer and a policy owner are COMMON_FORBIDDEN and no owner is called")
  void onlyAdminGeneratesReports() {
    assertFailure(
        h.bus.send(new GenerateAdminReport(AdminReportType.REGISTRATIONS, FROM, TO, h.officer)),
        Codes.FORBIDDEN,
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.send(new GenerateAdminReport(AdminReportType.REGISTRATIONS, FROM, TO, h.policyOwner)),
        Codes.FORBIDDEN,
        ErrorKind.FORBIDDEN);

    assertThat(h.calls.size()).isZero();
    assertThat(h.audit.size()).isZero();
  }

  // ------------------------------------------------------------------ A37

  @Test
  @DisplayName(
      "T-BC14-A37 AC-BC14-29 ListPurgeRuns(10): BC-10 recentPurgeRuns(10) returns two runs, both shown with status and counts, in BC-10's order; reading audits nothing")
  void purgeRuns() {
    PurgeRunRow first =
        new PurgeRunRow(h.ids.newUuid(), FROM, FROM.plusSeconds(60), "COMPLETED", 120);
    PurgeRunRow second = new PurgeRunRow(h.ids.newUuid(), TO, TO.plusSeconds(30), "FAILED", 0);
    h.activityReports.purgeRuns(List.of(second, first));

    List<PurgeRunRow> runs = assertSuccess(h.bus.ask(new ListPurgeRuns(10, h.admin)));

    assertThat(runs).containsExactly(second, first);
    assertThat(h.calls.of("activityReports.recentPurgeRuns").get(0).args()).containsExactly(10);
    assertThat(h.audit.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A37 AC-BC14-29 a BC-10 outage is BACK_OFFICE_UPSTREAM_UNAVAILABLE; an officer is COMMON_FORBIDDEN")
  void purgeRunsOutageAndRole() {
    h.activityReports.failing(
        "recentPurgeRuns", Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Down."));

    assertFailure(
        h.bus.ask(new ListPurgeRuns(10, h.admin)),
        Codes.UPSTREAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);
    assertFailure(
        h.bus.ask(new ListPurgeRuns(10, h.officer)), Codes.FORBIDDEN, ErrorKind.FORBIDDEN);
  }
}
