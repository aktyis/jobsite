package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobposting.acceptance.support.Codes;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.application.command.ArchiveJobPostingCommand;
import org.jobsite.jobposting.application.command.ChangeVisibilityCommand;
import org.jobsite.jobposting.application.command.EditJobPostingCommand;
import org.jobsite.jobposting.application.command.ExtendDeadlineCommand;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.application.command.RenewJobPostingCommand;
import org.jobsite.jobposting.application.command.ResumeJobPostingCommand;
import org.jobsite.jobposting.application.query.JobPostingSummaryView;
import org.jobsite.jobposting.application.query.ListJobPostingsQuery;
import org.jobsite.jobposting.application.query.StatusHistoryEntryView;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.events.JobArchived;
import org.jobsite.jobposting.contracts.events.JobPaused;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobposting.domain.model.JobPostingStatus;
import org.jobsite.jobposting.domain.model.VisibilityType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S3 — owner lifecycle (pause, resume, archive), status history, my postings list. */
@Tag("BC-07")
class OwnerLifecycleAcceptanceTest {

  private final JobPostingHarness h = new JobPostingHarness();

  @Test
  @DisplayName(
      "AC-BC07-16 AC-BC07-18 pause -> PAUSED + JobPaused, not searchable; resume -> ACTIVE + JobPublished carrying the first publishedAt (Q-BC07-P08); archive -> ARCHIVED + JobArchived; one history entry per change with from, to, at, actor EMPLOYER + user")
  void pauseResumeArchive() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    Instant publishedAt = h.view(id).publishedAt();
    h.events.clear();

    h.clock.advance(Duration.ofHours(1));
    Instant pausedAt = h.clock.instant();
    assertSuccess(h.bus.send(new PauseJobPostingCommand(e.actor(), id)));
    assertThat(h.view(id).status()).isEqualTo("PAUSED");
    assertThat(h.view(id).searchable()).isFalse();

    h.clock.advance(Duration.ofHours(1));
    assertSuccess(h.bus.send(new ResumeJobPostingCommand(e.actor(), id)));
    assertThat(h.view(id).status()).isEqualTo("ACTIVE");
    assertThat(h.view(id).publishedAt()).isEqualTo(publishedAt);

    h.clock.advance(Duration.ofHours(1));
    assertSuccess(h.bus.send(new ArchiveJobPostingCommand(e.actor(), id)));
    assertThat(h.view(id).status()).isEqualTo("ARCHIVED");
    assertThat(h.view(id).searchable()).isFalse();

    assertThat(h.eventsFor(id))
        .containsExactly(
            new JobPaused(id),
            new JobPublished(
                id,
                e.employerId(),
                PostingSourceType.EMPLOYER,
                publishedAt,
                h.view(id).deadline()),
            new JobArchived(id));
    List<JobPostingStatusChangeView> history = h.history(id);
    assertThat(history)
        .extracting(JobPostingStatusChangeView::fromStatus, JobPostingStatusChangeView::toStatus)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(null, "DRAFT"),
            org.assertj.core.groups.Tuple.tuple("DRAFT", "ACTIVE"),
            org.assertj.core.groups.Tuple.tuple("ACTIVE", "PAUSED"),
            org.assertj.core.groups.Tuple.tuple("PAUSED", "ACTIVE"),
            org.assertj.core.groups.Tuple.tuple("ACTIVE", "ARCHIVED"));
    assertThat(history).allSatisfy(c -> {
      assertThat(c.actorType()).isEqualTo("EMPLOYER");
      assertThat(c.actorId()).isEqualTo(e.owner().value());
    });
    assertThat(history.get(2).at()).isEqualTo(pausedAt);
    for (int i = 1; i < history.size(); i++) {
      assertThat(history.get(i).sequence()).isEqualTo(history.get(i - 1).sequence() + 1);
    }
  }

  @Test
  @DisplayName(
      "BC07-Q17 a PAUSED posting whose deadline has passed may be resumed: ACTIVE + JobPublished")
  void resumeAfterDeadline() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e, h.details().deadline(h.today().plusDays(1), true));
    assertSuccess(h.bus.send(new PauseJobPostingCommand(e.actor(), id)));
    h.clock.advance(Duration.ofDays(3));

    assertSuccess(h.bus.send(new ResumeJobPostingCommand(e.actor(), id)));

    assertThat(h.view(id).status()).isEqualTo("ACTIVE");
    assertThat(h.events(JobPublished.class, id)).hasSize(2);
  }

  private void assertInvalidTransition(String what, Supplier<Result<Void>> call) {
    Result<Void> r = call.get();
    assertThat(r.isFailure()).as("%s must be refused", what).isTrue();
    assertThat(r.error().code()).as(what).isEqualTo(Codes.INVALID_TRANSITION);
    assertThat(r.error().kind()).as(what).isEqualTo(ErrorKind.INVALID_STATE);
    assertThat(r.error().message()).as(what).isNotBlank();
  }

  @Test
  @DisplayName(
      "AC-BC07-15 INV-BC07-01 INV-BC07-15 transitions outside §5.2 -> JOB_POSTING_INVALID_TRANSITION (INVALID_STATE) with a message: pause/resume a DRAFT, resume/renew an ACTIVE posting, every owner command on an ARCHIVED posting; nothing changes, no event")
  void invalidTransitions() {
    Emp e = h.givenEmployer();
    JobPostingId draft = h.givenDraft(e);
    JobPostingId active = h.givenActive(e);
    JobPostingId archived = h.givenArchived(e);
    long archivedVersion = assertSuccess(h.getAs(e.actor(), archived)).version();
    h.events.clear();

    assertInvalidTransition(
        "pause DRAFT", () -> h.bus.send(new PauseJobPostingCommand(e.actor(), draft)));
    assertInvalidTransition(
        "resume DRAFT", () -> h.bus.send(new ResumeJobPostingCommand(e.actor(), draft)));
    assertInvalidTransition(
        "resume ACTIVE", () -> h.bus.send(new ResumeJobPostingCommand(e.actor(), active)));
    assertInvalidTransition(
        "renew ACTIVE",
        () ->
            h.bus.send(
                new RenewJobPostingCommand(e.actor(), active, h.today().plusDays(60), true)));
    assertInvalidTransition("publish ARCHIVED", () -> h.publish(e, archived));
    assertInvalidTransition(
        "pause ARCHIVED", () -> h.bus.send(new PauseJobPostingCommand(e.actor(), archived)));
    assertInvalidTransition(
        "resume ARCHIVED", () -> h.bus.send(new ResumeJobPostingCommand(e.actor(), archived)));
    assertInvalidTransition(
        "archive ARCHIVED", () -> h.bus.send(new ArchiveJobPostingCommand(e.actor(), archived)));
    assertInvalidTransition(
        "renew ARCHIVED",
        () ->
            h.bus.send(
                new RenewJobPostingCommand(e.actor(), archived, h.today().plusDays(60), true)));
    assertInvalidTransition(
        "edit ARCHIVED",
        () ->
            h.bus.send(
                new EditJobPostingCommand(
                    e.actor(), archived, h.details().title("New").build(), archivedVersion)));
    assertInvalidTransition(
        "extend ARCHIVED",
        () ->
            h.bus.send(
                new ExtendDeadlineCommand(e.actor(), archived, h.today().plusDays(90))));
    assertInvalidTransition(
        "visibility ARCHIVED",
        () ->
            h.bus.send(
                new ChangeVisibilityCommand(e.actor(), archived, VisibilityType.PRIVATE, null)));
    assertInvalidTransition(
        "reinstate ACTIVE (admin)", () -> h.moderation.reinstate(active, JobPostingHarness.ADMIN));
    assertInvalidTransition(
        "remove ACTIVE (admin, G-XQ-42)",
        () -> h.moderation.remove(active, JobPostingHarness.ADMIN, "duplicate"));
    assertInvalidTransition(
        "suspend DRAFT (admin)",
        () ->
            h.moderation.suspend(
                draft, JobPostingHarness.ADMIN, JobSuspensionReason.POLICY_VIOLATION, null));

    assertThat(h.view(draft).status()).isEqualTo("DRAFT");
    assertThat(h.view(active).status()).isEqualTo("ACTIVE");
    assertThat(h.view(archived).status()).isEqualTo("ARCHIVED");
    assertThat(h.view(archived).title()).isNotEqualTo("New");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC07-14 the status set is exactly DRAFT, ACTIVE, PAUSED, EXPIRED, ARCHIVED, SUSPENDED")
  void statusSet() {
    assertThat(JobPostingStatus.values())
        .extracting(Enum::name)
        .containsExactly("DRAFT", "ACTIVE", "PAUSED", "EXPIRED", "ARCHIVED", "SUSPENDED");
  }

  @Test
  @DisplayName(
      "T-BC07-A15 AC-BC07-19 GetStatusHistory: another employer's member -> JOB_POSTING_NOT_OWNER; the owner and an ADMIN get the ordered list (from, to, at, actor, actorId); unknown id -> JOB_POSTING_NOT_FOUND")
  void statusHistoryAccess() {
    Emp a = h.givenEmployer();
    Emp b = h.givenEmployer();
    JobPostingId id = h.givenActive(a);

    assertFailure(h.historyAs(b.actor(), id), Codes.NOT_OWNER, ErrorKind.FORBIDDEN);
    List<StatusHistoryEntryView> own = assertSuccess(h.historyAs(a.actor(), id));
    List<StatusHistoryEntryView> admin = assertSuccess(h.historyAs(JobPostingHarness.admin(), id));
    assertThat(own)
        .extracting(StatusHistoryEntryView::from, StatusHistoryEntryView::to)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(null, "DRAFT"),
            org.assertj.core.groups.Tuple.tuple("DRAFT", "ACTIVE"));
    assertThat(own.get(1).actor()).isEqualTo("EMPLOYER");
    assertThat(own.get(1).actorId()).isEqualTo(a.owner().value());
    assertThat(own.get(1).at()).isEqualTo(JobPostingHarness.T0);
    assertThat(admin).extracting(StatusHistoryEntryView::sequence)
        .containsExactlyElementsOf(own.stream().map(StatusHistoryEntryView::sequence).toList());
    assertFailure(
        h.historyAs(a.actor(), new JobPostingId(UUID.randomUUID())),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "AC-BC07-18 every status change stores the actor type and id: PARTNER_IMPORT + partnerId on import, SYSTEM (no id) on expiry, ADMIN + adminId on suspension")
  void historyActors() {
    JobPostingId partner = h.givenPartnerPosting("R-1");
    Emp e = h.givenEmployer();
    JobPostingId suspended = h.givenActive(e);
    h.givenSuspended(suspended);
    JobPostingId expired = h.givenExpired(e);

    JobPostingStatusChangeView imported = h.history(partner).get(0);
    assertThat(imported.fromStatus()).isNull();
    assertThat(imported.toStatus()).isEqualTo("ACTIVE");
    assertThat(imported.actorType()).isEqualTo("PARTNER_IMPORT");
    assertThat(imported.actorId()).isEqualTo(JobPostingHarness.PARTNER.value());
    List<JobPostingStatusChangeView> exp = h.history(expired);
    assertThat(exp.get(exp.size() - 1).toStatus()).isEqualTo("EXPIRED");
    assertThat(exp.get(exp.size() - 1).actorType()).isEqualTo("SYSTEM");
    assertThat(exp.get(exp.size() - 1).actorId()).isNull();
    List<JobPostingStatusChangeView> sus = h.history(suspended);
    assertThat(sus.get(sus.size() - 1).toStatus()).isEqualTo("SUSPENDED");
    assertThat(sus.get(sus.size() - 1).actorType()).isEqualTo("ADMIN");
    assertThat(sus.get(sus.size() - 1).actorId()).isEqualTo(JobPostingHarness.ADMIN.value());
  }

  @Test
  @DisplayName(
      "T-BC07-A16 AC-BC07-26 ListJobPostings as a member lists only the own employer's postings with their status (status filter, paging); no partner postings; a non-member -> JOB_POSTING_NOT_EMPLOYER_MEMBER; size 101 -> JOB_POSTING_VALIDATION_FAILED")
  void listOwnPostings() {
    Emp a = h.givenEmployer();
    Emp b = h.givenEmployer();
    JobPostingId draft = h.givenDraft(a);
    JobPostingId active = h.givenActive(a);
    JobPostingId paused = h.givenPaused(a);
    JobPostingId other = h.givenActive(b);
    h.givenPartnerPosting("R-1");

    Page<JobPostingSummaryView> all =
        assertSuccess(h.bus.ask(new ListJobPostingsQuery(a.actor(), Set.of(), null, 0, 20)));
    assertThat(all.totalItems()).isEqualTo(3);
    assertThat(all.items())
        .extracting(JobPostingSummaryView::id, JobPostingSummaryView::status)
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(draft.value(), "DRAFT"),
            org.assertj.core.groups.Tuple.tuple(active.value(), "ACTIVE"),
            org.assertj.core.groups.Tuple.tuple(paused.value(), "PAUSED"));
    assertThat(all.items()).extracting(JobPostingSummaryView::id).doesNotContain(other.value());

    Page<JobPostingSummaryView> onlyActive =
        assertSuccess(
            h.bus.ask(
                new ListJobPostingsQuery(
                    h.givenRecruiter(a), Set.of(JobPostingStatus.ACTIVE), null, 0, 20)));
    assertThat(onlyActive.items()).extracting(JobPostingSummaryView::id).containsExactly(active.value());

    Page<JobPostingSummaryView> paged =
        assertSuccess(h.bus.ask(new ListJobPostingsQuery(a.actor(), Set.of(), null, 1, 2)));
    assertThat(paged.items()).hasSize(1);
    assertThat(paged.totalItems()).isEqualTo(3);

    assertFailure(
        h.bus.ask(
            new ListJobPostingsQuery(
                TestActors.employerOwner(h.newUser()), Set.of(), null, 0, 20)),
        Codes.NOT_EMPLOYER_MEMBER,
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.ask(new ListJobPostingsQuery(a.actor(), Set.of(), null, 0, 101)),
        Codes.VALIDATION_FAILED,
        ErrorKind.VALIDATION);
    assertThat(
            assertSuccess(
                    h.bus.ask(
                        new ListJobPostingsQuery(
                            a.actor(), Set.of(), PostingSourceType.PARTNER, 0, 20)))
                .items())
        .isEmpty();
  }
}
