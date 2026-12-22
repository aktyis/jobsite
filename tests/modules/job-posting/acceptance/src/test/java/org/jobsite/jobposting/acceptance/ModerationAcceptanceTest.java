package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.JobPostingHarness.ADMIN;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.acceptance.support.Codes;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.acceptance.support.LogCapture;
import org.jobsite.jobposting.application.command.ArchiveJobPostingCommand;
import org.jobsite.jobposting.application.command.ChangeVisibilityCommand;
import org.jobsite.jobposting.application.command.EditJobPostingCommand;
import org.jobsite.jobposting.application.command.ExtendDeadlineCommand;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.application.command.RenewJobPostingCommand;
import org.jobsite.jobposting.application.command.ResumeJobPostingCommand;
import org.jobsite.jobposting.application.query.ListJobPostingsQuery;
import org.jobsite.jobposting.application.query.StatusHistoryEntryView;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.events.JobArchived;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobposting.domain.model.VisibilityType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 — moderation through {@code JobPostingModerationApi} (BC-14, US-57, Saga §7
 * ModerationAction steps 1/3/5c). #28 follows the merged contract (§Q P3-BC07-P01 / P3-BC07-C28):
 * {@code JobSuspended(jobPostingId, JobSuspensionReason reasonCode, AdminId moderatorId)}, {@code
 * suspend(id, adminId, reasonCode, note)}; the history stores the code name; the optional note is
 * ADMIN-only and never enters an event, a log or an employer-facing view.
 */
@Tag("BC-07")
class ModerationAcceptanceTest {

  private static final String NOTE = "Moderator note: reported by Rana Haddad, 0599123456";

  private final JobPostingHarness h = new JobPostingHarness();

  private JobPostingStatusChangeView last(JobPostingId id) {
    List<JobPostingStatusChangeView> history = h.history(id);
    return history.get(history.size() - 1);
  }

  @Test
  @DisplayName(
      "T-BC07-A14 U14 AC-BC07-24 AC-BC07-25 P3-BC07-C28 suspend(id, admin, MISLEADING_OR_FRAUDULENT, note) -> SUSPENDED, not searchable, JobSuspended(id, reasonCode, moderatorId), history (ADMIN, adminId, reason = code name); reinstate -> ACTIVE + JobPublished (first publishedAt), history (ADMIN, adminId)")
  void suspendAndReinstate() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    Instant firstPublished = h.view(id).publishedAt();
    h.events.clear();
    h.clock.advance(Duration.ofHours(2));
    Instant suspendedAt = h.clock.instant();

    assertSuccess(
        h.moderation.suspend(id, ADMIN, JobSuspensionReason.MISLEADING_OR_FRAUDULENT, NOTE));

    assertThat(h.view(id).status()).isEqualTo("SUSPENDED");
    assertThat(h.view(id).searchable()).isFalse();
    assertThat(h.eventsFor(id))
        .containsExactly(new JobSuspended(id, JobSuspensionReason.MISLEADING_OR_FRAUDULENT, ADMIN));
    JobPostingStatusChangeView suspended = last(id);
    assertThat(suspended.fromStatus()).isEqualTo("ACTIVE");
    assertThat(suspended.toStatus()).isEqualTo("SUSPENDED");
    assertThat(suspended.actorType()).isEqualTo("ADMIN");
    assertThat(suspended.actorId()).isEqualTo(ADMIN.value());
    assertThat(suspended.reason()).isEqualTo("MISLEADING_OR_FRAUDULENT");
    assertThat(suspended.at()).isEqualTo(suspendedAt);

    h.clock.advance(Duration.ofHours(2));
    assertSuccess(h.moderation.reinstate(id, ADMIN));

    assertThat(h.view(id).status()).isEqualTo("ACTIVE");
    assertThat(h.view(id).searchable()).isTrue();
    assertThat(h.eventsFor(id))
        .containsExactly(
            new JobSuspended(id, JobSuspensionReason.MISLEADING_OR_FRAUDULENT, ADMIN),
            new JobPublished(
                id,
                e.employerId(),
                PostingSourceType.EMPLOYER,
                firstPublished,
                h.view(id).deadline()));
    JobPostingStatusChangeView reinstated = last(id);
    assertThat(reinstated.fromStatus()).isEqualTo("SUSPENDED");
    assertThat(reinstated.toStatus()).isEqualTo("ACTIVE");
    assertThat(reinstated.actorType()).isEqualTo("ADMIN");
    assertThat(reinstated.actorId()).isEqualTo(ADMIN.value());
  }

  @Test
  @DisplayName(
      "AC-BC07-24 §5.2 a PAUSED posting can be suspended (PAUSED->SUSPENDED, JobSuspended); every JobSuspensionReason code is accepted and recorded by name")
  void suspendFromPausedAndEveryCode() {
    Emp e = h.givenEmployer();
    JobPostingId paused = h.givenPaused(e);
    assertSuccess(
        h.moderation.suspend(paused, ADMIN, JobSuspensionReason.LABOR_LAW_VIOLATION, null));
    assertThat(last(paused).fromStatus()).isEqualTo("PAUSED");
    assertThat(h.events(JobSuspended.class, paused))
        .containsExactly(new JobSuspended(paused, JobSuspensionReason.LABOR_LAW_VIOLATION, ADMIN));

    for (JobSuspensionReason code : JobSuspensionReason.values()) {
      JobPostingId id = h.givenActive(e);
      assertSuccess(h.moderation.suspend(id, ADMIN, code, null));
      assertThat(last(id).reason()).isEqualTo(code.name());
      assertThat(h.events(JobSuspended.class, id))
          .containsExactly(new JobSuspended(id, code, ADMIN));
    }
  }

  @Test
  @DisplayName(
      "U13 AC-BC07-23 INV-BC07-06 suspend with a null reason code -> JOB_POSTING_REASON_REQUIRED (VALIDATION); remove with a blank or null reason -> JOB_POSTING_REASON_REQUIRED; nothing changes, no event")
  void reasonRequired() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    h.events.clear();

    assertFailure(
        h.moderation.suspend(id, ADMIN, null, NOTE), Codes.REASON_REQUIRED, ErrorKind.VALIDATION);
    assertThat(h.view(id).status()).isEqualTo("ACTIVE");

    h.givenSuspended(id);
    h.events.clear();
    assertFailure(
        h.moderation.remove(id, ADMIN, "  "), Codes.REASON_REQUIRED, ErrorKind.VALIDATION);
    assertFailure(h.moderation.remove(id, ADMIN, null), Codes.REASON_REQUIRED);
    assertThat(h.view(id).status()).isEqualTo("SUSPENDED");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC07-A22 AC-BC07-23 AC-BC07-25 G-XQ-42 BC-14 remove flow on an ACTIVE posting: suspend then remove -> ARCHIVED; events in order JobSuspended, JobArchived; 2 ADMIN history entries (code name, then the removal reason); remove straight from ACTIVE -> JOB_POSTING_INVALID_TRANSITION")
  void removeFlow() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    h.events.clear();

    assertFailure(
        h.moderation.remove(id, ADMIN, "fraud"), Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);
    assertSuccess(h.moderation.suspend(id, ADMIN, JobSuspensionReason.POLICY_VIOLATION, null));
    assertSuccess(h.moderation.remove(id, ADMIN, "Duplicate of a removed advert"));

    assertThat(h.view(id).status()).isEqualTo("ARCHIVED");
    assertThat(h.eventsFor(id))
        .containsExactly(
            new JobSuspended(id, JobSuspensionReason.POLICY_VIOLATION, ADMIN), new JobArchived(id));
    List<JobPostingStatusChangeView> history = h.history(id);
    List<JobPostingStatusChangeView> admin =
        history.stream().filter(c -> c.actorType().equals("ADMIN")).toList();
    assertThat(admin)
        .extracting(
            JobPostingStatusChangeView::fromStatus,
            JobPostingStatusChangeView::toStatus,
            JobPostingStatusChangeView::reason)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("ACTIVE", "SUSPENDED", "POLICY_VIOLATION"),
            org.assertj.core.groups.Tuple.tuple(
                "SUSPENDED", "ARCHIVED", "Duplicate of a removed advert"));
    assertThat(admin).allSatisfy(c -> assertThat(c.actorId()).isEqualTo(ADMIN.value()));
  }

  @Test
  @DisplayName(
      "P3-BC07-P01 P3-OUTBOX-PII the moderator note stays inside BC-07: not in JobSuspended (3 components), not in JobPostingView, not in the reason of the status history; the employer's history view has no note, an ADMIN's has it; no log line carries it")
  void noteStaysInside() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);

    try (LogCapture logs = new LogCapture()) {
      assertSuccess(
          h.moderation.suspend(id, ADMIN, JobSuspensionReason.INAPPROPRIATE_CONTENT, NOTE));
      assertSuccess(h.moderation.reinstate(id, ADMIN));
      assertSuccess(h.moderation.suspend(id, ADMIN, JobSuspensionReason.POLICY_VIOLATION, NOTE));

      assertThat(logs.texts()).noneMatch(t -> t.contains("Rana") || t.contains("0599123456"));
    }

    assertThat(
            Arrays.stream(JobSuspended.class.getRecordComponents()).map(RecordComponent::getName))
        .containsExactly("jobPostingId", "reasonCode", "moderatorId");
    for (IntegrationEvent event : h.events.events()) {
      assertThat(event.toString()).doesNotContain("Rana").doesNotContain("0599123456");
    }
    assertThat(h.view(id).toString()).doesNotContain("Rana");
    assertThat(assertSuccess(h.getAs(e.actor(), id)).toString()).doesNotContain("Rana");
    assertThat(
            assertSuccess(h.bus.ask(new ListJobPostingsQuery(e.actor(), Set.of(), null, 0, 20)))
                .toString())
        .doesNotContain("Rana");
    assertThat(h.history(id))
        .allSatisfy(c -> assertThat(String.valueOf(c.reason())).doesNotContain("Rana"));

    List<StatusHistoryEntryView> employerView = assertSuccess(h.historyAs(e.actor(), id));
    assertThat(employerView)
        .allSatisfy(v -> {
          assertThat(v.moderatorNote()).isNull();
          assertThat(v.toString()).doesNotContain("Rana");
        });
    StatusHistoryEntryView employerLast = employerView.get(employerView.size() - 1);
    assertThat(employerLast.reason()).isEqualTo("POLICY_VIOLATION");

    List<StatusHistoryEntryView> adminView =
        assertSuccess(h.historyAs(JobPostingHarness.admin(), id));
    List<StatusHistoryEntryView> suspensions =
        adminView.stream().filter(v -> "SUSPENDED".equals(v.to())).toList();
    assertThat(suspensions).hasSize(2);
    assertThat(suspensions).allSatisfy(v -> assertThat(v.moderatorNote()).isEqualTo(NOTE));
    assertThat(adminView.stream().filter(v -> !"SUSPENDED".equals(v.to())))
        .allSatisfy(v -> assertThat(v.moderatorNote()).isNull());
  }

  @Test
  @DisplayName(
      "T-BC07-U15 AC-BC07-17 INV-BC07-06 on a SUSPENDED posting the owner's resume, edit, extend, archive and visibility change -> JOB_POSTING_SUSPENDED_LOCKED (INVALID_STATE); pause and renew -> JOB_POSTING_INVALID_TRANSITION (INVALID_STATE; package §10 lists no SUSPENDED_LOCKED for them); only reinstate returns it to ACTIVE")
  void employerLocked() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    h.givenSuspended(id);
    // read the version AFTER the suspension: holds for any check order and any version scheme
    long version = assertSuccess(h.getAs(e.actor(), id)).version();
    h.events.clear();
    Map<String, Supplier<Result<Void>>> locked = new java.util.LinkedHashMap<>();
    locked.put("resume", () -> h.bus.send(new ResumeJobPostingCommand(e.actor(), id)));
    locked.put(
        "edit",
        () ->
            h.bus.send(
                new EditJobPostingCommand(
                    e.actor(), id, h.details().title("Sneaky").build(), version)));
    locked.put(
        "extend",
        () -> h.bus.send(new ExtendDeadlineCommand(e.actor(), id, h.today().plusDays(90))));
    locked.put("archive", () -> h.bus.send(new ArchiveJobPostingCommand(e.actor(), id)));
    locked.put(
        "visibility",
        () -> h.bus.send(new ChangeVisibilityCommand(e.actor(), id, VisibilityType.PRIVATE, null)));

    for (Map.Entry<String, Supplier<Result<Void>>> call : locked.entrySet()) {
      Result<Void> r = call.getValue().get();
      assertThat(r.isFailure()).as(call.getKey()).isTrue();
      assertThat(r.error().code()).as(call.getKey()).isEqualTo(Codes.SUSPENDED_LOCKED);
      assertThat(r.error().kind()).as(call.getKey()).isEqualTo(ErrorKind.INVALID_STATE);
    }
    for (Result<Void> r :
        List.of(
            h.bus.send(new PauseJobPostingCommand(e.actor(), id)),
            h.bus.send(new RenewJobPostingCommand(e.actor(), id, h.today().plusDays(60), true)))) {
      assertThat(r.isFailure()).isTrue();
      assertThat(r.error().code()).isEqualTo(Codes.INVALID_TRANSITION);
      assertThat(r.error().kind()).isEqualTo(ErrorKind.INVALID_STATE);
    }
    assertThat(h.view(id).status()).isEqualTo("SUSPENDED");
    assertThat(h.view(id).title()).isNotEqualTo("Sneaky");
    assertThat(h.events.events()).isEmpty();

    assertSuccess(h.moderation.reinstate(id, ADMIN));
    assertThat(h.view(id).status()).isEqualTo("ACTIVE");
  }

  @Test
  @DisplayName(
      "AC-BC07-20 moderation applies to partner postings with the same state machine and events: suspend -> JobSuspended; reinstate -> JobPublished(employerId null, PARTNER); unknown ids -> JOB_POSTING_NOT_FOUND")
  void partnerAndUnknown() {
    JobPostingId id = h.givenPartnerPosting("R-5");
    Instant publishedAt = h.view(id).publishedAt();
    h.events.clear();

    assertSuccess(
        h.moderation.suspend(id, ADMIN, JobSuspensionReason.DISCRIMINATORY_REQUIREMENT, null));
    assertSuccess(h.moderation.reinstate(id, ADMIN));

    assertThat(h.eventsFor(id))
        .containsExactly(
            new JobSuspended(id, JobSuspensionReason.DISCRIMINATORY_REQUIREMENT, ADMIN),
            new JobPublished(
                id, null, PostingSourceType.PARTNER, publishedAt, h.view(id).deadline()));
    JobPostingId unknown = new JobPostingId(UUID.randomUUID());
    assertFailure(
        h.moderation.suspend(unknown, ADMIN, JobSuspensionReason.POLICY_VIOLATION, null),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertFailure(h.moderation.reinstate(unknown, ADMIN), Codes.NOT_FOUND);
    assertFailure(h.moderation.remove(unknown, ADMIN, "x"), Codes.NOT_FOUND);
  }
}
