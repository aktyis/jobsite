package org.jobsite.partnerintegration.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ADMIN;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.GOVERNORATE;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.PARTNER_NOTE;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.SOURCE_NAME;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.csv;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.csvWithHeader;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.link;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.row;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.assertSuccess;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalLocation;
import org.jobsite.partnerintegration.acceptance.support.Codes;
import org.jobsite.partnerintegration.acceptance.support.LogCapture;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.Partner;
import org.jobsite.partnerintegration.application.command.ImportRunSummary;
import org.jobsite.partnerintegration.application.query.ImportRunView;
import org.jobsite.partnerintegration.contracts.events.JobImportedFromPartner;
import org.jobsite.partnerintegration.domain.model.ComplianceIssue;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S6 — ImportRunWorker + ImportPartnerJob, the package §14.1 worked slice (AC-07 … AC-11,
 * AC-13, AC-14; INV-BC08-05/06/07/10; SAGA PartnerJobIngest step 2, T-SAGA-PartnerJobIngest-02,
 * -03, -07; Q-BC08-P07, P10, P15, P16).
 */
@Tag("BC-08")
class ImportProcessingAcceptanceTest {

  private final PartnerIntegrationHarness h = new PartnerIntegrationHarness();

  private static String status(ImportRunView v) {
    return String.valueOf(v.status());
  }

  private static void assertCounts(
      ImportRunView v, int total, int accepted, int rejected, int unchanged) {
    assertThat(status(v)).isEqualTo("COMPLETED");
    assertThat(v.totalRows()).as("total").isEqualTo(total);
    assertThat(v.accepted()).as("accepted").isEqualTo(accepted);
    assertThat(v.rejected()).as("rejected").isEqualTo(rejected);
    assertThat(v.unchanged()).as("unchanged").isEqualTo(unchanged);
  }

  /** {@code "rowNumber code field"} of every row error, in row order. */
  private static List<String> errors(ImportRunView v) {
    return v.rowErrors().stream()
        .map(e -> e.rowNumber() + " " + e.code() + " " + e.field())
        .toList();
  }

  @Test
  @DisplayName(
      "T-BC08-A04 AC-BC08-07 AC-BC08-10 5 rows (3 valid, 1 non-compliant, 1 bad date): exactly 3 JobImportedFromPartner, run COMPLETED (total 5, accepted 3, rejected 2), 2 row errors with row numbers: row 2 TRANSFORM_FAILED field VALID_THROUGH, row 4 SCHEMA_ORG_NONCOMPLIANT with the BC-07 issue field")
  void mixedFile() {
    Partner p = h.givenImportReady();
    h.compliance.rejectIdentifier(
        "R-4",
        new ComplianceIssue("validThrough", "NOT_IN_PAST", "validThrough must be in the future"));
    byte[] file =
        csv(
            row("R-1", "Accountant"),
            row("R-2", "Driver", "2026-31-12", "Full time", link("R-2")),
            row("R-3", "Nurse"),
            row("R-4", "Teacher"),
            row("R-5", "Engineer"));

    ImportRunView run = h.importAndProcess(p, file);

    assertCounts(run, 5, 3, 2, 0);
    assertThat(errors(run))
        .containsExactly(
            "2 " + Codes.TRANSFORM_FAILED + " VALID_THROUGH",
            "4 " + Codes.SCHEMA_ORG_NONCOMPLIANT + " validThrough");
    assertThat(h.importedRefs(p.id())).containsExactly("R-1", "R-3", "R-5");
    assertThat(run.rowErrors())
        .as("Q-BC08-P16 row error messages never echo raw CSV values")
        .allSatisfy(e -> assertThat(e.message()).isNotBlank().doesNotContain("2026-31-12"));
  }

  @Test
  @DisplayName(
      "AC-BC08-07 AC-BC08-08 AC-BC08-09 INV-BC08-07 §14.1 the accepted row's #35: externalJobRef, sourceUrl = the row's URL, sourceName = website host without www., kernel CanonicalJobPosting translated through the active mapping (DateFormat, EnumLookup), hiringOrganizationName falls back to sourceName, aggregateId = partnerId")
  void eventContent() {
    Partner p = h.givenImportReady();

    h.importAndProcess(p, csv(row("R-42", "Accountant", "31/12/2026", "دوام كامل", link("R-42"))));

    List<JobImportedFromPartner> events = h.imported(p.id());
    assertThat(events).hasSize(1);
    JobImportedFromPartner e = events.get(0);
    assertThat(e.partnerId()).isEqualTo(p.id());
    assertThat(e.aggregateId()).isEqualTo(p.id().value().toString());
    assertThat(e.externalJobRef()).isEqualTo("R-42");
    assertThat(e.sourceUrl()).isEqualTo(URI.create("https://samplejobsite.ps/j/R-42"));
    assertThat(e.sourceName()).isEqualTo(SOURCE_NAME);
    CanonicalJobPosting job = e.canonicalJob();
    assertThat(job.title()).isEqualTo("Accountant");
    assertThat(job.description()).isEqualTo("Details of Accountant");
    assertThat(job.datePosted()).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThat(job.validThrough()).isEqualTo(LocalDate.of(2026, 12, 31));
    assertThat(job.employmentType()).containsExactly("FULL_TIME");
    assertThat(job.hiringOrganizationName()).isEqualTo(SOURCE_NAME);
    assertThat(job.jobLocation()).isEqualTo(new CanonicalLocation(GOVERNORATE, null));
    assertThat(job.url()).isEqualTo(URI.create("https://samplejobsite.ps/j/R-42"));
    assertThat(job.identifier()).isEqualTo("R-42");
    assertThat(job.skills()).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-BC08-10 T-BC08-U15 the unmapped partner column (partner_notes) leaves no trace in the published #35")
  void unmappedColumnsDropped() {
    Partner p = h.givenImportReady();

    h.importAndProcess(p, csv(row("R-1", "Accountant")));

    JobImportedFromPartner e = h.imported(p.id()).get(0);
    assertThat(e.toString()).doesNotContain(PARTNER_NOTE).doesNotContain("partner_notes");
  }

  @Test
  @DisplayName(
      "AC-BC08-07 a mapped hiring organization column wins over the sourceName fallback (G-XQ-38)")
  void hiringOrganizationMapped() {
    Partner p = h.givenApproved(PartnerIntegrationHarness.WEBSITE);
    Set<FieldMapping> m = new HashSet<>(PartnerIntegrationHarness.standardMappings());
    m.add(new FieldMapping("company", StandardField.HIRING_ORGANIZATION_NAME, null));
    h.givenActiveMapping(p, m);

    h.importAndProcess(
        p,
        csvWithHeader(
            PartnerIntegrationHarness.HEADER + ",company",
            row("R-1", "Accountant") + ",Acme Ramallah"));

    assertThat(h.imported(p.id()).get(0).canonicalJob().hiringOrganizationName())
        .isEqualTo("Acme Ramallah");
  }

  @Test
  @DisplayName(
      "T-SAGA-PartnerJobIngest-02 AC-BC08-09 1 valid row + 1 row without URL: one #35; row 2 error PARTNER_INTEGRATION_BACKLINK_MISSING with its row number")
  void rowWithoutUrl() {
    Partner p = h.givenImportReady();

    ImportRunView run =
        h.importAndProcess(
            p, csv(row("R-1", "Accountant"), row("R-2", "Driver", "31/12/2026", "Full time", "")));

    assertCounts(run, 2, 1, 1, 0);
    assertThat(errors(run)).hasSize(1);
    assertThat(run.rowErrors().get(0).rowNumber()).isEqualTo(2);
    assertThat(run.rowErrors().get(0).code()).isEqualTo(Codes.BACKLINK_MISSING);
    assertThat(h.importedRefs(p.id())).containsExactly("R-1");
  }

  @Test
  @DisplayName(
      "INV-BC08-06 INV-BC08-07 more row rejections: no identifier -> PARTNER_INTEGRATION_IDENTIFIER_MISSING; an employment type outside the lookup table -> TRANSFORM_FAILED field EMPLOYMENT_TYPE; no event for either")
  void otherRejections() {
    Partner p = h.givenImportReady();

    ImportRunView run =
        h.importAndProcess(
            p,
            csv(
                row("", "Accountant", "31/12/2026", "Full time", link("X")),
                row("R-2", "Driver", "31/12/2026", "Weekend shifts", link("R-2"))));

    assertCounts(run, 2, 0, 2, 0);
    assertThat(run.rowErrors())
        .extracting(e -> e.rowNumber() + " " + e.code())
        .containsExactly("1 " + Codes.IDENTIFIER_MISSING, "2 " + Codes.TRANSFORM_FAILED);
    assertThat(run.rowErrors().get(1).field()).isEqualTo("EMPLOYMENT_TYPE");
    assertThat(h.imported(p.id())).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC08-A05 T-SAGA-PartnerJobIngest-03 AC-BC08-13 the same file imported twice: second run COMPLETED with unchanged=3, accepted 0, no new #35")
  void sameFileTwice() {
    Partner p = h.givenImportReady();
    byte[] file = csv(row("R-1", "Accountant"), row("R-2", "Driver"), row("R-3", "Nurse"));
    assertCounts(h.importAndProcess(p, file), 3, 3, 0, 0);

    ImportRunView second = h.importAndProcess(p, file);

    assertCounts(second, 3, 0, 0, 3);
    assertThat(second.rowErrors()).isEmpty();
    assertThat(h.imported(p.id())).hasSize(3);
  }

  @Test
  @DisplayName(
      "T-BC08-A06 AC-BC08-13 the same file with one row changed: exactly one new #35, for that externalJobRef, with the new content")
  void oneRowChanged() {
    Partner p = h.givenImportReady();
    h.importAndProcess(p, csv(row("R-1", "Accountant"), row("R-2", "Driver"), row("R-3", "Nurse")));

    ImportRunView second =
        h.importAndProcess(
            p, csv(row("R-1", "Accountant"), row("R-2", "Senior Driver"), row("R-3", "Nurse")));

    assertCounts(second, 3, 1, 0, 2);
    List<JobImportedFromPartner> all = h.imported(p.id());
    assertThat(all).hasSize(4);
    assertThat(all.get(3).externalJobRef()).isEqualTo("R-2");
    assertThat(all.get(3).canonicalJob().title()).isEqualTo("Senior Driver");
  }

  @Test
  @DisplayName("G-XQ-40 the hash is per partner: two partners importing the same refs both publish")
  void hashPerPartner() {
    Partner a = h.givenImportReady();
    Partner b = h.givenImportReady("https://other-jobs.ps");
    byte[] file = csv(row("R-1", "Accountant"));

    h.importAndProcess(a, file);
    ImportRunView second = h.importAndProcess(b, file);

    assertCounts(second, 1, 1, 0, 0);
    assertThat(h.imported(b.id())).hasSize(1);
    assertThat(h.imported(b.id()).get(0).sourceName()).isEqualTo("other-jobs.ps");
  }

  @Test
  @DisplayName(
      "T-BC08-A07 AC-BC08-07 Q-BC08-P15 the file lacks the column of a mapped required field (deadline): every row rejected with TRANSFORM_FAILED field VALID_THROUGH; 0 events")
  void missingColumn() {
    Partner p = h.givenImportReady();
    String header = "job_id,title,details,posted,type,city,link";
    byte[] file =
        csvWithHeader(
            header,
            "R-1,Accountant,Details,01/12/2026,Full time,Hebron," + link("R-1"),
            "R-2,Driver,Details,01/12/2026,Full time,Hebron," + link("R-2"));

    ImportRunView run = h.importAndProcess(p, file);

    assertCounts(run, 2, 0, 2, 0);
    assertThat(errors(run))
        .containsExactly(
            "1 " + Codes.TRANSFORM_FAILED + " VALID_THROUGH",
            "2 " + Codes.TRANSFORM_FAILED + " VALID_THROUGH");
    assertThat(h.imported(p.id())).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC08-A11 AC-BC08-14 G-XQ-41 ImportPartnerFile returns QUEUED immediately and no event exists before the worker runs; processNext then completes the run with its events; a further processNext with nothing queued changes nothing")
  void asynchronous() {
    Partner p = h.givenImportReady();
    h.events.clear();

    ImportRunSummary s =
        h.givenQueued(p, p.actor(), csv(row("R-1", "Accountant"), row("R-2", "Driver")), false);

    assertThat(s.status()).isEqualTo("QUEUED");
    assertThat(h.events.events()).isEmpty();

    h.worker.processNext();

    assertCounts(h.run(p, s.importRunId()), 2, 2, 0, 0);
    assertThat(h.importedRefs(p.id())).containsExactly("R-1", "R-2");
    assertThat(h.runs.content(s.importRunId())).as("file_content cleared at the end").isNull();
    assertThat(h.runs.get(s.importRunId()).finishedAt()).isEqualTo(h.clock.instant());

    h.worker.processNext();
    assertThat(h.imported(p.id())).hasSize(2);
  }

  @Test
  @DisplayName("§7 ImportRunWorker picks the oldest QUEUED run first, one run per processNext")
  void oldestFirst() {
    Partner p = h.givenImportReady();
    Partner q = h.givenImportReady("https://other-jobs.ps");
    UUID first = h.givenQueued(p, p.actor(), csv(row("R-1", "Accountant")), false).importRunId();
    h.clock.advance(Duration.ofSeconds(5));
    UUID second = h.givenQueued(q, q.actor(), csv(row("Q-1", "Driver")), false).importRunId();

    h.worker.processNext();

    assertThat(status(h.run(p, first))).isEqualTo("COMPLETED");
    assertThat(status(h.run(q, second))).isEqualTo("QUEUED");
    h.worker.processNext();
    assertThat(status(h.run(q, second))).isEqualTo("COMPLETED");
  }

  @Test
  @DisplayName(
      "T-BC08-A12 T-SAGA-PartnerJobIngest-07 AC-BC08-11 the partner is suspended (admin facade, other thread) after row 1 was accepted: rows 2-3 rejected PARTNER_INTEGRATION_PARTNER_NOT_APPROVED, row 1 keeps its #35, nothing else is published; the run completes")
  void suspendedDuringRun() {
    Partner p = h.givenImportReady();
    h.events.clear();
    h.partners.onLoadOnce(
        () -> h.refs.contains(p.id(), "R-1"),
        () -> assertSuccess(h.admin.suspend(p.id(), ADMIN, "abuse")));

    ImportRunView run =
        h.importAndProcess(
            p, csv(row("R-1", "Accountant"), row("R-2", "Driver"), row("R-3", "Nurse")));

    assertThat(h.partners.hookPending()).as("the suspension happened during the run").isFalse();
    assertCounts(run, 3, 1, 2, 0);
    assertThat(errors(run))
        .extracting(s -> s.substring(0, s.lastIndexOf(' ')))
        .containsExactly("2 " + Codes.PARTNER_NOT_APPROVED, "3 " + Codes.PARTNER_NOT_APPROVED);
    assertThat(h.importedRefs(p.id())).containsExactly("R-1");
    assertThat(h.eventsFor(p.id())).hasSize(1);
    assertThat(String.valueOf(h.details(p.id()).status())).isEqualTo("SUSPENDED");
  }

  @Test
  @DisplayName(
      "Q-BC08-P10 a row whose processing throws (BC-07 compliance fault) is recorded as PARTNER_INTEGRATION_ROW_FAILED, no hash is stored, the worker continues and the run completes; no log line carries the row's raw values (plan rule 8)")
  void rowFaultRecorded() {
    Partner p = h.givenImportReady();
    h.compliance.failIdentifier("R-2");

    ImportRunView run;
    try (LogCapture logs = new LogCapture()) {
      run =
          h.importAndProcess(
              p, csv(row("R-1", "Accountant"), row("R-2", "Driver"), row("R-3", "Nurse")));
      assertThat(logs.texts()).noneMatch(t -> t.contains("Driver"));
    }

    assertCounts(run, 3, 2, 1, 0);
    assertThat(run.rowErrors())
        .extracting(e -> e.rowNumber() + " " + e.code())
        .containsExactly("2 " + Codes.ROW_FAILED);
    assertThat(h.importedRefs(p.id())).containsExactly("R-1", "R-3");
    assertThat(h.refs.contains(p.id(), "R-2")).as("no hash stored, a re-upload retries").isFalse();
  }

  @Test
  @DisplayName(
      "AC-BC08-14 G-XQ-41 GetImportRun after the run: status, ignoreUnchangedHash, counts and PI row errors ordered by row number")
  void reportAfterRun() {
    Partner p = h.givenImportReady();
    ImportRunSummary s =
        h.givenQueued(
            p,
            p.actor(),
            csv(
                row("R-1", "Accountant", "31/12/2026", "Full time", ""),
                row("R-2", "Driver"),
                row("R-3", "Nurse", "bad", "Full time", link("R-3"))),
            false);
    h.worker.processNext();

    ImportRunView v = h.run(p, s.importRunId());

    assertThat(v.importRunId()).isEqualTo(s.importRunId());
    assertThat(v.ignoreUnchangedHash()).isFalse();
    assertCounts(v, 3, 1, 2, 0);
    assertThat(v.rowErrors()).extracting(e -> e.rowNumber()).containsExactly(1, 3);
    assertThat(v.rowErrors())
        .allSatisfy(e -> assertThat(Objects.toString(e.message())).isNotBlank());
  }
}
