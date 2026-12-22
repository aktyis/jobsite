package org.jobsite.partnerintegration.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ADMIN;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ADMIN_ACTOR;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.HEADER;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.T0;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.WEBSITE;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.csv;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.row;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.assertSuccess;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.IntStream;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.acceptance.support.Codes;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.Partner;
import org.jobsite.partnerintegration.application.PartnerIntegrationSettings;
import org.jobsite.partnerintegration.application.command.ImportPartnerFileCommand;
import org.jobsite.partnerintegration.application.command.ImportRunSummary;
import org.jobsite.partnerintegration.application.query.ImportRunView;
import org.jobsite.partnerintegration.domain.model.ImportRun;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 — ImportPartnerFile intake and GetImportRun (package §7 {@code
 * ImportPartnerFileService}, §10, §14.1 steps 1-2; INV-BC08-05/11; Q-SAGA-06; Q-BC08-P12, P13).
 * Rows are processed by the worker only (S6).
 */
@Tag("BC-08")
class ImportIntakeAcceptanceTest {

  private final PartnerIntegrationHarness h = new PartnerIntegrationHarness();

  private static final byte[] THREE_ROWS =
      csv(row("R-1", "Accountant"), row("R-2", "Driver"), row("R-3", "Nurse"));

  @Test
  @DisplayName(
      "T-BC08-A11 AC-BC08-14 (intake) ImportPartnerFile with a valid CSV: Success QUEUED with a run id, ignoreUnchangedHash false, totalRows 3, counts 0; the run is stored with file name, content and starter; no event")
  void queuesRun() {
    Partner p = h.givenImportReady();
    h.events.clear();

    ImportRunSummary s = assertSuccess(h.startImport(p, p.actor(), THREE_ROWS, false));

    assertThat(s.importRunId()).isNotNull();
    assertThat(s.status()).isEqualTo("QUEUED");
    assertThat(s.ignoreUnchangedHash()).isFalse();
    assertThat(s.totalRows()).isEqualTo(3);
    assertThat(s.accepted()).isZero();
    assertThat(s.rejected()).isZero();
    assertThat(s.unchanged()).isZero();
    ImportRun stored = h.runs.get(s.importRunId());
    assertThat(stored.partnerId()).isEqualTo(p.id());
    assertThat(stored.startedBy()).isEqualTo(p.user());
    assertThat(stored.fileName()).isEqualTo("jobs.csv");
    assertThat(String.valueOf(stored.status())).isEqualTo("QUEUED");
    assertThat(stored.queuedAt()).isEqualTo(T0);
    assertThat(h.runs.content(s.importRunId())).isEqualTo(THREE_ROWS);
    assertThat(h.events.events()).isEmpty();

    ImportRunView view = h.run(p, s.importRunId());
    assertThat(String.valueOf(view.status())).isEqualTo("QUEUED");
    assertThat(view.rowErrors()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC08-A08 AC-BC08-11 ImportPartnerFile for a SUSPENDED partner -> PARTNER_INTEGRATION_PARTNER_NOT_APPROVED (INVALID_STATE, 409); no run created")
  void suspendedRefused() {
    Partner p = h.givenImportReady();
    assertSuccess(h.admin.suspend(p.id(), ADMIN, "abuse"));

    assertFailure(
        h.startImport(p, p.actor(), THREE_ROWS, false),
        Codes.PARTNER_NOT_APPROVED,
        ErrorKind.INVALID_STATE);

    assertThat(h.runs.count()).isZero();
  }

  @Test
  @DisplayName(
      "AC-BC08-11 INV-BC08-05 a REGISTERED partner -> PARTNER_NOT_APPROVED; an APPROVED partner without ACTIVE mapping (draft only) -> PARTNER_INTEGRATION_NO_ACTIVE_MAPPING (INVALID_STATE); no run")
  void notApprovedOrNoActiveMapping() {
    Partner registered = h.givenRegistered(WEBSITE);
    h.givenActiveMapping(registered, PartnerIntegrationHarness.standardMappings());
    Partner approved = h.givenApproved("https://other-jobs.ps");
    assertSuccess(
        h.saveDraft(approved, approved.actor(), PartnerIntegrationHarness.standardMappings()));

    assertFailure(
        h.startImport(registered, registered.actor(), THREE_ROWS, false),
        Codes.PARTNER_NOT_APPROVED);
    assertFailure(
        h.startImport(approved, approved.actor(), THREE_ROWS, false),
        Codes.NO_ACTIVE_MAPPING,
        ErrorKind.INVALID_STATE);

    assertThat(h.runs.count()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC08-A16 AC-BC08-17 the partner's own user with ignoreUnchangedHash=true -> COMMON_FORBIDDEN (FORBIDDEN), no run; with false -> QUEUED, ignoreUnchangedHash false")
  void partnerCannotIgnoreHash() {
    Partner p = h.givenImportReady();

    assertFailure(
        h.startImport(p, p.actor(), THREE_ROWS, true), Codes.COMMON_FORBIDDEN, ErrorKind.FORBIDDEN);
    assertThat(h.runs.count()).isZero();

    ImportRunSummary s = assertSuccess(h.startImport(p, p.actor(), THREE_ROWS, false));
    assertThat(s.status()).isEqualTo("QUEUED");
    assertThat(s.ignoreUnchangedHash()).isFalse();
    assertThat(h.runs.count()).isOne();
  }

  @Test
  @DisplayName(
      "AC-BC08-17 an ADMIN may queue with ignoreUnchangedHash=true: QUEUED, the flag is stored with the run")
  void adminMayIgnoreHash() {
    Partner p = h.givenImportReady();

    ImportRunSummary s = assertSuccess(h.startImport(p, ADMIN_ACTOR, THREE_ROWS, true));

    assertThat(s.ignoreUnchangedHash()).isTrue();
    assertThat(h.runs.get(s.importRunId()).ignoreUnchangedHash()).isTrue();
    assertThat(h.run(p, s.importRunId()).ignoreUnchangedHash()).isTrue();
  }

  @Test
  @DisplayName(
      "Q-BC08-P13 check order: the flag check (COMMON_FORBIDDEN) comes before the status check, so a partner user with ignoreUnchangedHash=true on a SUSPENDED partner gets COMMON_FORBIDDEN")
  void forbiddenBeforeStatus() {
    Partner p = h.givenImportReady();
    assertSuccess(h.admin.suspend(p.id(), ADMIN, "abuse"));

    assertFailure(h.startImport(p, p.actor(), THREE_ROWS, true), Codes.COMMON_FORBIDDEN);
  }

  @Test
  @DisplayName(
      "INV-BC08-11 another partner's user -> PARTNER_INTEGRATION_NOT_PARTNER_USER (FORBIDDEN); unknown partner -> PARTNER_INTEGRATION_NOT_FOUND (NOT_FOUND); no run")
  void accessRefused() {
    Partner p = h.givenImportReady();
    Partner other = h.givenRegistered("https://other-jobs.ps");

    assertFailure(
        h.startImport(p, other.actor(), THREE_ROWS, false),
        Codes.NOT_PARTNER_USER,
        ErrorKind.FORBIDDEN);
    PartnerId unknown = new PartnerId(UUID.fromString("00000000-0000-4000-a000-0000000dead8"));
    assertFailure(
        h.bus.send(
            new ImportPartnerFileCommand(
                ADMIN_ACTOR, unknown, PartnerIntegrationHarness.file(THREE_ROWS), false)),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);

    assertThat(h.runs.count()).isZero();
  }

  @Test
  @DisplayName(
      "Q-BC08-P12 a file that is not UTF-8, an empty file, a duplicate header -> PARTNER_INTEGRATION_FILE_UNREADABLE (VALIDATION, 400); no run")
  void unreadable() {
    Partner p = h.givenImportReady();
    byte[] latin1 = (HEADER + "\r\n" + row("R-1", "Café")).getBytes(StandardCharsets.ISO_8859_1);
    byte[] duplicateHeader = "job_id,job_id\r\nR-1,R-1\r\n".getBytes(StandardCharsets.UTF_8);

    for (byte[] content : new byte[][] {latin1, new byte[0], duplicateHeader}) {
      assertFailure(
          h.startImport(p, p.actor(), content, false), Codes.FILE_UNREADABLE, ErrorKind.VALIDATION);
    }
    assertThat(h.runs.count()).isZero();
  }

  @Test
  @DisplayName(
      "BC08-Q12 Q-BC08-P12 defaults: max 10 MB (10485760 bytes), 5000 rows, stuck-after PT30M")
  void defaults() {
    PartnerIntegrationSettings d = PartnerIntegrationSettings.defaults();

    assertThat(d.maxBytes()).isEqualTo(10_485_760L);
    assertThat(d.maxRows()).isEqualTo(5000);
    assertThat(d.stuckAfter()).isEqualTo(Duration.ofMinutes(30));
  }

  @Test
  @DisplayName(
      "BC08-Q12 a file over max-bytes -> PARTNER_INTEGRATION_FILE_TOO_LARGE (VALIDATION, 413); exactly max-bytes is accepted; no run for the refused one")
  void tooManyBytes() {
    byte[] ok = csv(row("R-1", "Accountant"));
    PartnerIntegrationHarness small =
        new PartnerIntegrationHarness(
            new PartnerIntegrationSettings(Duration.ofMinutes(30), ok.length, 5000));
    Partner p = small.givenImportReady();
    byte[] tooBig = Arrays.copyOf(ok, ok.length + 1);
    tooBig[tooBig.length - 1] = '\n';

    assertFailure(
        small.startImport(p, p.actor(), tooBig, false), Codes.FILE_TOO_LARGE, ErrorKind.VALIDATION);
    assertThat(small.runs.count()).isZero();
    assertSuccess(small.startImport(p, p.actor(), ok, false));
  }

  @Test
  @DisplayName(
      "BC08-Q12 Q-BC08-P12 more data rows than max-rows -> PARTNER_INTEGRATION_FILE_TOO_LARGE; exactly max-rows is accepted")
  void tooManyRows() {
    PartnerIntegrationHarness small =
        new PartnerIntegrationHarness(
            new PartnerIntegrationSettings(Duration.ofMinutes(30), 10_485_760L, 3));
    Partner p = small.givenImportReady();
    String[] four =
        IntStream.rangeClosed(1, 4).mapToObj(i -> row("R-" + i, "Job " + i)).toArray(String[]::new);

    assertFailure(small.startImport(p, p.actor(), csv(four), false), Codes.FILE_TOO_LARGE);
    assertThat(small.runs.count()).isZero();
    assertThat(
            assertSuccess(small.startImport(p, p.actor(), csv(Arrays.copyOf(four, 3)), false))
                .totalRows())
        .isEqualTo(3);
  }

  @Test
  @DisplayName(
      "AC-BC08-14 GetImportRun: owner and ADMIN read the run; another partner's user -> NOT_PARTNER_USER; unknown run, or a run of another partner -> PARTNER_INTEGRATION_IMPORT_RUN_NOT_FOUND (NOT_FOUND)")
  void getImportRunAccess() {
    Partner p = h.givenImportReady();
    Partner other = h.givenImportReady("https://other-jobs.ps");
    UUID mine = assertSuccess(h.startImport(p, p.actor(), THREE_ROWS, false)).importRunId();
    UUID theirs =
        assertSuccess(h.startImport(other, other.actor(), THREE_ROWS, false)).importRunId();

    assertThat(assertSuccess(h.askRun(p, p.actor(), mine)).importRunId()).isEqualTo(mine);
    assertThat(assertSuccess(h.askRun(p, ADMIN_ACTOR, mine)).importRunId()).isEqualTo(mine);
    assertFailure(h.askRun(p, other.actor(), mine), Codes.NOT_PARTNER_USER, ErrorKind.FORBIDDEN);
    assertFailure(
        h.askRun(p, p.actor(), UUID.fromString("00000000-0000-4000-a000-00000000beef")),
        Codes.IMPORT_RUN_NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertFailure(h.askRun(p, p.actor(), theirs), Codes.IMPORT_RUN_NOT_FOUND);
  }
}
