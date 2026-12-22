package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobposting.acceptance.support.Codes;
import org.jobsite.jobposting.acceptance.support.Details;
import org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.application.command.ArchiveJobPostingCommand;
import org.jobsite.jobposting.application.command.ChangeVisibilityCommand;
import org.jobsite.jobposting.application.command.EditJobPostingCommand;
import org.jobsite.jobposting.application.command.ExtendDeadlineCommand;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.application.command.RenewJobPostingCommand;
import org.jobsite.jobposting.application.command.ResumeJobPostingCommand;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.events.JobDeadlineExtended;
import org.jobsite.jobposting.contracts.events.JobUpdated;
import org.jobsite.jobposting.domain.model.VisibilityType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S4 — edit, extend the deadline, change visibility (US-39). */
@Tag("BC-07")
class EditDeadlineVisibilityAcceptanceTest {

  private final JobPostingHarness h = new JobPostingHarness();

  private long version(Emp e, JobPostingId id) {
    return assertSuccess(h.getAs(e.actor(), id)).version();
  }

  private Result<Void> edit(Emp e, JobPostingId id, Details d) {
    return h.bus.send(new EditJobPostingCommand(e.actor(), id, d.build(), version(e, id)));
  }

  @Test
  @DisplayName(
      "T-BC07-A05 AC-BC07-10 edit of an ACTIVE posting changing title and salary -> saved; JobUpdated(changedFields = [title, salaryRange])")
  void editActive() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    h.events.clear();

    assertSuccess(edit(e, id, h.details().title("Lead Java Developer").salary("5000.00", "7000.00")));

    JobPostingView v = h.view(id);
    assertThat(v.title()).isEqualTo("Lead Java Developer");
    assertThat(v.salaryMax()).isEqualByComparingTo("7000");
    assertThat(v.status()).isEqualTo("ACTIVE");
    List<JobUpdated> updated = h.events(JobUpdated.class, id);
    assertThat(updated).hasSize(1);
    assertThat(updated.get(0).changedFields()).containsExactlyInAnyOrder("title", "salaryRange");
    assertThat(h.eventsFor(id)).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC07-10 XR-43 changedFields vocabulary: only the locality changed -> [location]; only the governorate -> [location]; only the work arrangement (same location) -> [workFormat]; only the headcount -> [headcount]")
  void changedFieldsVocabulary() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    record Step(String changedField, Details details) {}
    List<Step> steps =
        List.of(
            new Step(
                "location",
                h.details().work(WorkArrangement.PHYSICAL, FakeTaxonomyCodeChecker.RAMALLAH, null)),
            new Step(
                "location",
                h.details().work(WorkArrangement.PHYSICAL, FakeTaxonomyCodeChecker.HEBRON, null)),
            new Step(
                "workFormat",
                h.details().work(WorkArrangement.HYBRID, FakeTaxonomyCodeChecker.HEBRON, null)),
            new Step(
                "headcount",
                h.details()
                    .work(WorkArrangement.HYBRID, FakeTaxonomyCodeChecker.HEBRON, null)
                    .headcount(9)));

    for (Step step : steps) {
      h.events.clear();
      assertSuccess(edit(e, id, step.details()));
      List<JobUpdated> updated = h.events(JobUpdated.class, id);
      assertThat(updated).as(step.changedField()).hasSize(1);
      assertThat(updated.get(0).changedFields())
          .as(step.changedField())
          .containsExactly(step.changedField());
    }
  }

  @Test
  @DisplayName(
      "T-BC07-A06 edit of a PAUSED posting (and of a DRAFT) is saved without any event")
  void editWithoutEvent() {
    Emp e = h.givenEmployer();
    JobPostingId paused = h.givenPaused(e);
    JobPostingId draft = h.givenDraft(e);
    h.events.clear();

    assertSuccess(edit(e, paused, h.details().title("Paused but edited")));
    assertSuccess(edit(e, draft, h.details().title("Draft edited")));

    assertThat(h.view(paused).title()).isEqualTo("Paused but edited");
    assertThat(h.view(paused).status()).isEqualTo("PAUSED");
    assertThat(h.view(draft).title()).isEqualTo("Draft edited");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC07-A07 Q-BC07-P07 edit with a stale expectedVersion -> JOB_POSTING_CONCURRENT_MODIFICATION (CONFLICT); a save that loses the optimistic-lock race returns the same failure; nothing changes, no event")
  void staleVersion() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    long current = version(e, id);
    h.events.clear();

    assertFailure(
        h.bus.send(
            new EditJobPostingCommand(
                e.actor(), id, h.details().title("Stale").build(), current + 1)),
        Codes.CONCURRENT_MODIFICATION,
        ErrorKind.CONFLICT);
    assertThat(h.view(id).title()).isNotEqualTo("Stale");

    h.postings.failNextSave(
        Error.conflict(Codes.CONCURRENT_MODIFICATION, "version mismatch on job_posting"));
    assertFailure(
        h.bus.send(
            new EditJobPostingCommand(e.actor(), id, h.details().title("Raced").build(), current)),
        Codes.CONCURRENT_MODIFICATION);
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC07-07 INV-BC07-02 a member of employer B gets JOB_POSTING_NOT_OWNER (FORBIDDEN) for every owner command on A's posting; a partner posting cannot be edited by an employer; nothing changes, no event")
  void onlyTheOwner() {
    Emp a = h.givenEmployer();
    Emp b = h.givenEmployer();
    JobPostingId id = h.givenActive(a);
    JobPostingId partner = h.givenPartnerPosting("R-7");
    long v = version(a, id);
    long partnerVersion = assertSuccess(h.getAs(JobPostingHarness.admin(), partner)).version();
    Actor intruder = b.actor();
    h.events.clear();
    Map<String, Supplier<Result<Void>>> calls = new java.util.LinkedHashMap<>();
    calls.put(
        "edit",
        () ->
            h.bus.send(
                new EditJobPostingCommand(intruder, id, h.details().title("Hijack").build(), v)));
    calls.put(
        "extend",
        () -> h.bus.send(new ExtendDeadlineCommand(intruder, id, h.today().plusDays(90))));
    calls.put(
        "visibility",
        () ->
            h.bus.send(
                new ChangeVisibilityCommand(intruder, id, VisibilityType.PRIVATE, null)));
    calls.put("pause", () -> h.bus.send(new PauseJobPostingCommand(intruder, id)));
    calls.put("resume", () -> h.bus.send(new ResumeJobPostingCommand(intruder, id)));
    calls.put("archive", () -> h.bus.send(new ArchiveJobPostingCommand(intruder, id)));
    calls.put(
        "renew",
        () ->
            h.bus.send(
                new RenewJobPostingCommand(intruder, id, h.today().plusDays(90), true)));
    calls.put("publish", () -> h.publish(b, id));
    calls.put(
        "edit partner posting",
        () ->
            h.bus.send(
                new EditJobPostingCommand(
                    a.actor(), partner, h.details().title("Mine now").build(), partnerVersion)));

    for (Map.Entry<String, Supplier<Result<Void>>> call : calls.entrySet()) {
      Result<Void> r = call.getValue().get();
      assertThat(r.isFailure()).as(call.getKey()).isTrue();
      assertThat(r.error().code()).as(call.getKey()).isEqualTo(Codes.NOT_OWNER);
      assertThat(r.error().kind()).as(call.getKey()).isEqualTo(ErrorKind.FORBIDDEN);
    }
    JobPostingView after = h.view(id);
    assertThat(after.status()).isEqualTo("ACTIVE");
    assertThat(after.title()).isNotEqualTo("Hijack");
    assertThat(after.visibility()).isEqualTo("PUBLIC");
    assertThat(h.view(partner).title()).isNotEqualTo("Mine now");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC07-05 INV-BC07-13 U30 an edit of an ACTIVE posting that drops a required field is refused (JOB_POSTING_VALIDATION_FAILED naming contractType, VALIDATION; INV-13 form validation runs on every save, before compliance); the posting stays as it was, no event")
  void editCannotMakeActiveInvalid() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    h.events.clear();

    Result<Void> r = edit(e, id, h.details().contractType(null));

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(Codes.VALIDATION_FAILED);
    assertThat(r.error().kind()).isEqualTo(ErrorKind.VALIDATION);
    assertThat(r.error().message()).contains("contractType");
    assertThat(h.view(id).contractType()).isEqualTo(ContractType.FULL_TIME.name());
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC07-05 INV-BC07-03 U30 an edit of an ACTIVE posting that passes the form rules but fails Schema.org compliance (deadline on the publication date, so validThrough is not after datePosted) -> JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT (VALIDATION); the posting keeps its deadline; no event")
  void editCannotMakeActiveNonCompliant() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    LocalDate before = h.view(id).deadline();
    h.events.clear();

    Result<Void> r = edit(e, id, h.details().deadline(h.today(), true));

    assertFailure(r, Codes.SCHEMA_ORG_NONCOMPLIANT, ErrorKind.VALIDATION);
    assertThat(h.view(id).deadline()).isEqualTo(before);
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC07-08 INV-BC07-05 extend: later date on ACTIVE and on PAUSED -> deadline updated + JobDeadlineExtended(newDeadline); equal or earlier -> JOB_POSTING_DEADLINE_NOT_LATER (VALIDATION, 422); DRAFT -> updated silently; EXPIRED -> JOB_POSTING_INVALID_TRANSITION (use renew)")
  void extendDeadline() {
    Emp e = h.givenEmployer();
    JobPostingId active = h.givenActive(e);
    JobPostingId paused = h.givenPaused(e);
    JobPostingId draft = h.givenDraft(e);
    LocalDate current = h.view(active).deadline();
    h.events.clear();

    assertFailure(
        h.bus.send(new ExtendDeadlineCommand(e.actor(), active, current)),
        Codes.DEADLINE_NOT_LATER,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(new ExtendDeadlineCommand(e.actor(), active, current.minusDays(5))),
        Codes.DEADLINE_NOT_LATER);
    assertThat(h.events.events()).isEmpty();

    LocalDate later = current.plusDays(14);
    assertSuccess(h.bus.send(new ExtendDeadlineCommand(e.actor(), active, later)));
    assertSuccess(h.bus.send(new ExtendDeadlineCommand(e.actor(), paused, later)));
    assertSuccess(h.bus.send(new ExtendDeadlineCommand(e.actor(), draft, later)));

    assertThat(h.view(active).deadline()).isEqualTo(later);
    assertThat(h.view(paused).deadline()).isEqualTo(later);
    assertThat(h.view(draft).deadline()).isEqualTo(later);
    assertThat(h.eventsFor(active)).containsExactly(new JobDeadlineExtended(active, later));
    assertThat(h.eventsFor(paused)).containsExactly(new JobDeadlineExtended(paused, later));
    assertThat(h.eventsFor(draft)).isEmpty();

    JobPostingId expired = h.givenExpired(e);
    assertFailure(
        h.bus.send(new ExtendDeadlineCommand(e.actor(), expired, h.today().plusDays(30))),
        Codes.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
  }

  @Test
  @DisplayName(
      "AC-BC07-09 visibility PUBLIC, PRIVATE, TARGETED(audience): on ACTIVE each change -> JobUpdated([visibility]); searchable only when PUBLIC; TARGETED without audience or PRIVATE with an audience -> JOB_POSTING_VALIDATION_FAILED; on DRAFT no event")
  void visibility() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    JobPostingId draft = h.givenDraft(e);
    h.events.clear();

    assertSuccess(
        h.bus.send(new ChangeVisibilityCommand(e.actor(), id, VisibilityType.PRIVATE, null)));
    assertThat(h.view(id).visibility()).isEqualTo("PRIVATE");
    assertThat(h.view(id).searchable()).isFalse();

    assertSuccess(
        h.bus.send(
            new ChangeVisibilityCommand(e.actor(), id, VisibilityType.TARGETED, "alumni")));
    assertThat(h.view(id).visibility()).isEqualTo("TARGETED");
    assertThat(h.view(id).visibilityAudience()).isEqualTo("alumni");
    assertThat(h.view(id).searchable()).isFalse();

    assertSuccess(
        h.bus.send(new ChangeVisibilityCommand(e.actor(), id, VisibilityType.PUBLIC, null)));
    assertThat(h.view(id).searchable()).isTrue();

    assertFailure(
        h.bus.send(new ChangeVisibilityCommand(e.actor(), id, VisibilityType.TARGETED, "")),
        Codes.VALIDATION_FAILED,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(new ChangeVisibilityCommand(e.actor(), id, VisibilityType.PRIVATE, "x")),
        Codes.VALIDATION_FAILED);
    assertSuccess(
        h.bus.send(new ChangeVisibilityCommand(e.actor(), draft, VisibilityType.PRIVATE, null)));

    List<JobUpdated> updated = h.events(JobUpdated.class, id);
    assertThat(updated).hasSize(3);
    assertThat(updated).allSatisfy(u -> assertThat(u.changedFields()).containsExactly("visibility"));
    assertThat(h.eventsFor(draft)).isEmpty();
    assertThat(h.view(draft).visibility()).isEqualTo("PRIVATE");
  }
}
