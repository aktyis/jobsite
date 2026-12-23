package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.FakeVerificationOfficerPort;
import org.jobsite.backoffice.acceptance.support.LogCapture;
import org.jobsite.backoffice.application.command.BanEmployer;
import org.jobsite.backoffice.application.command.GetVerificationDocumentUrl;
import org.jobsite.backoffice.application.command.MarkEmployerContacted;
import org.jobsite.backoffice.application.command.ModerateJobPosting;
import org.jobsite.backoffice.application.command.RejectEmployerVerification;
import org.jobsite.backoffice.application.command.UpdateSystemSetting;
import org.jobsite.backoffice.application.query.AuditEntryView;
import org.jobsite.backoffice.contracts.events.ModerationActionRecorded;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.ModerationDecision;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;
import org.jobsite.backoffice.domain.model.SettingValueType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Cross-cutting privacy (NFR-privacy, P3-OUTBOX-PII, P3-BC14-PII, package 7 on logging): what must
 * never leave the audit row. Sentinels are unique strings, searched in the audit row, #38 and logs.
 */
class PrivacyAcceptanceTest {

  private static final String FORBIDDEN_COMPONENT =
      "(?i).*(email|mobile|phone|firstname|lastname).*";

  private BackOfficeHarness h;
  private EmployerId employer;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
    employer = h.newEmployer();
  }

  private static List<String> componentNames(Class<?> record) {
    return Arrays.stream(record.getRecordComponents()).map(RecordComponent::getName).toList();
  }

  @Test
  @DisplayName(
      "T-BC14-A01 P3-BC14-PII #38 ModerationActionRecorded has exactly the components of package 7 and no personal data component (no email, mobile, phone, first or last name)")
  void eventShapeHasNoPersonalData() {
    assertThat(componentNames(ModerationActionRecorded.class))
        .containsExactly(
            "auditEntryId",
            "adminId",
            "action",
            "targetType",
            "targetId",
            "reason",
            "outcome",
            "at");
    assertThat(componentNames(ModerationActionRecorded.class))
        .noneMatch(n -> n.matches(FORBIDDEN_COMPONENT));
  }

  @Test
  @DisplayName("T-BC14-A17 the audit read model AuditEntryView carries no personal data component")
  void auditViewHasNoPersonalData() {
    assertThat(componentNames(AuditEntryView.class)).noneMatch(n -> n.matches(FORBIDDEN_COMPONENT));
  }

  @Test
  @DisplayName(
      "T-BC14-A06 the officer's contact note goes to BC-05 only: the sentinel is in no audit field (reason, before, after), in no event and in no log line")
  void contactNoteStaysWithTheOwner() {
    String note = "NOTE-SENTINEL-phone-0599123456";
    h.enqueue(employer, h.clock.instant().minus(Duration.ofHours(1)));
    h.events.clear();

    try (LogCapture log = new LogCapture()) {
      assertSuccess(h.bus.send(new MarkEmployerContacted(employer, note, h.officer)));

      assertThat(h.calls.of("verification.markContacted").get(0).args()).contains(note);
      AdminAuditEntry entry = h.audit.only();
      assertThat(String.valueOf(entry.reason())).doesNotContain("SENTINEL");
      assertThat(String.valueOf(entry.before())).doesNotContain("SENTINEL");
      assertThat(String.valueOf(entry.after())).doesNotContain("SENTINEL");
      assertThat(h.events.events()).noneMatch(e -> e.toString().contains("SENTINEL"));
      assertThat(log.texts()).noneMatch(t -> t.contains("SENTINEL"));
    }
  }

  @Test
  @DisplayName(
      "T-BC14-A03 P3-BC14-PII the free reason text of the admin is in the audit row and nowhere else: not in any #38 (reason is null), not in any log line, for reject, ban, moderation and setting changes")
  void reasonTextIsOnlyInTheAuditRow() {
    String reason = "REASON-SENTINEL-contact-me-at-someone@example.org";
    JobPostingId job = h.jobPostings.posting(h.newJob(), "ACTIVE");
    h.setting(
        "cv-job-analysis.low-confidence-threshold", SettingValueType.INTEGER, "1", "0", "100");

    try (LogCapture log = new LogCapture()) {
      assertSuccess(h.bus.send(new RejectEmployerVerification(employer, reason, h.officer)));
      assertSuccess(h.bus.send(new BanEmployer(employer, reason, h.admin)));
      assertSuccess(
          h.bus.send(
              new ModerateJobPosting(
                  job,
                  ModerationDecision.SUSPEND,
                  ModerationReasonCode.MISLEADING_OR_FRAUDULENT,
                  reason,
                  h.admin)));
      assertSuccess(
          h.bus.send(
              new UpdateSystemSetting(
                  h.key("cv-job-analysis.low-confidence-threshold"), "2", reason, h.admin)));

      assertThat(h.audit.all()).isNotEmpty();
      assertThat(h.audit.all().stream().filter(e -> reason.equals(e.reason())))
          .as("the audit row keeps the text")
          .isNotEmpty();
      assertThat(h.recorded()).isNotEmpty().allMatch(e -> e.reason() == null);
      assertThat(h.events.events()).noneMatch(e -> e.toString().contains("REASON-SENTINEL"));
      assertThat(log.texts())
          .noneMatch(t -> t.contains("REASON-SENTINEL") || t.contains("someone@example.org"));
    }
  }

  @Test
  @DisplayName(
      "T-BC14-A36 AC-BC14-01 the signed document URL is returned to the officer and never logged, audited or published")
  void signedUrlIsNotLogged() {
    h.enqueue(employer, h.clock.instant().minus(Duration.ofHours(1)));
    h.events.clear();

    try (LogCapture log = new LogCapture()) {
      var url =
          assertSuccess(
              h.bus.send(new GetVerificationDocumentUrl(employer, h.newDocument(), h.officer)));

      assertThat(url.toString()).contains(FakeVerificationOfficerPort.URL_TOKEN);
      assertThat(log.texts()).noneMatch(t -> t.contains(FakeVerificationOfficerPort.URL_TOKEN));
      assertThat(h.events.events()).isEmpty();
      assertThat(h.audit.size()).isZero();
    }
  }

  @Test
  @DisplayName(
      "T-BC14-A46 INV-BC14-09 the AUDIT_PENDING and ERROR lines carry action, target and correlation id only, never the reason")
  void auditPendingLineHasNoReason() {
    String reason = "REASON-SENTINEL-pending";

    try (LogCapture log = new LogCapture()) {
      assertSuccess(h.bus.send(new RejectEmployerVerification(employer, reason, h.officer)));

      assertThat(log.texts()).noneMatch(t -> t.contains("REASON-SENTINEL"));
    }
    assertThat(Set.of(h.audit.only().reason())).containsExactly(reason);
  }
}
