package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobposting.acceptance.support.Codes;
import org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.application.command.PublishJobPostingCommand;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobposting.domain.port.ReferenceKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S2 — publish a draft (package §14.1 worked slice); {@code JobPostingReader.findById}. */
@Tag("BC-07")
class PublishJobPostingAcceptanceTest {

  private final JobPostingHarness h = new JobPostingHarness();

  @Test
  @DisplayName(
      "T-BC07-A03 AC-BC07-03 clock 2026-11-28, taxonomy all active: publish -> ACTIVE, publishedAt = now, exactly one JobPublished(id, typed employerId E, EMPLOYER, publishedAt, deadline); history DRAFT->ACTIVE (EMPLOYER, user)")
  void publishes() {
    Emp e = h.givenEmployer();
    LocalDate deadline = LocalDate.of(2026, 12, 31);
    JobPostingId id = h.givenDraft(e, h.details().deadline(deadline, true));
    assertThat(h.today()).isEqualTo(LocalDate.of(2026, 11, 28));

    assertSuccess(h.publish(e, id));

    JobPostingView v = h.view(id);
    assertThat(v.status()).isEqualTo("ACTIVE");
    assertThat(v.publishedAt()).isEqualTo(JobPostingHarness.T0);
    assertThat(v.searchable()).isTrue();
    assertThat(h.eventsFor(id))
        .containsExactly(
            new JobPublished(
                id, e.employerId(), PostingSourceType.EMPLOYER, JobPostingHarness.T0, deadline));
    List<JobPostingStatusChangeView> history = h.history(id);
    assertThat(history).hasSize(2);
    JobPostingStatusChangeView last = history.get(1);
    assertThat(last.sequence()).isGreaterThan(history.get(0).sequence());
    assertThat(last.fromStatus()).isEqualTo("DRAFT");
    assertThat(last.toStatus()).isEqualTo("ACTIVE");
    assertThat(last.actorType()).isEqualTo("EMPLOYER");
    assertThat(last.actorId()).isEqualTo(e.owner().value());
    assertThat(last.at()).isEqualTo(JobPostingHarness.T0);
  }

  @Test
  @DisplayName(
      "T-BC07-A04 AC-BC07-04 INV-BC07-08 a required skill or the occupation retired in BC-02 after the draft was saved -> publish fails JOB_POSTING_INACTIVE_TAXONOMY_CODE (VALIDATION); still DRAFT; no event")
  void inactiveCodeBlocksPublish() {
    Emp e = h.givenEmployer();
    JobPostingId bySkill = h.givenDraft(e);
    JobPostingId byOccupation =
        h.givenDraft(
            e,
            h.details()
                .occupation(FakeTaxonomyCodeChecker.WELDER)
                .skills(FakeTaxonomyCodeChecker.WELDING));
    h.taxonomy.retireSkill(FakeTaxonomyCodeChecker.SQL);
    h.taxonomy.retireOccupation(FakeTaxonomyCodeChecker.WELDER);

    assertFailure(h.publish(e, bySkill), Codes.INACTIVE_TAXONOMY_CODE, ErrorKind.VALIDATION);
    assertFailure(h.publish(e, byOccupation), Codes.INACTIVE_TAXONOMY_CODE);

    assertThat(h.view(bySkill).status()).isEqualTo("DRAFT");
    assertThat(h.view(byOccupation).status()).isEqualTo("DRAFT");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC07-04 education and location are reference codes: create with an unknown EDUCATION_LEVEL code -> JOB_POSTING_INVALID_REFERENCE_CODE; AC-BC07-36 a LANGUAGE_LEVEL code retired after the draft blocks publish with JOB_POSTING_INVALID_REFERENCE_CODE")
  void referenceCodes() {
    Emp e = h.givenEmployer();
    assertFailure(
        h.create(e.actor(), h.details().education("MASTER-OF-NOTHING")),
        Codes.INVALID_REFERENCE_CODE);
    JobPostingId id = h.givenDraft(e);
    h.taxonomy.retireReference(ReferenceKind.LANGUAGE_LEVEL, "FLUENT");

    assertFailure(h.publish(e, id), Codes.INVALID_REFERENCE_CODE, ErrorKind.VALIDATION);

    assertThat(h.view(id).status()).isEqualTo("DRAFT");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-BC07-04 U04 at level A: deadline = today (Asia/Hebron) or already passed -> JOB_POSTING_DEADLINE_NOT_IN_FUTURE (VALIDATION, 422); still DRAFT; no event")
  void deadlineMustBeInTheFuture() {
    Emp e = h.givenEmployer();
    JobPostingId today = h.givenDraft(e, h.details().deadline(h.today(), true));
    assertFailure(h.publish(e, today), Codes.DEADLINE_NOT_IN_FUTURE, ErrorKind.VALIDATION);

    JobPostingId passed = h.givenDraft(e, h.details().deadline(h.today().plusDays(1), true));
    h.clock.advance(Duration.ofDays(2));
    assertFailure(h.publish(e, passed), Codes.DEADLINE_NOT_IN_FUTURE);

    assertThat(h.view(today).status()).isEqualTo("DRAFT");
    assertThat(h.view(passed).status()).isEqualTo("DRAFT");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "package §14.1 steps 3-5: a non-member -> JOB_POSTING_NOT_EMPLOYER_MEMBER; another employer's member -> JOB_POSTING_NOT_OWNER; unknown id -> JOB_POSTING_NOT_FOUND; publishing an ACTIVE posting -> JOB_POSTING_INVALID_TRANSITION (INVALID_STATE); exactly one JobPublished")
  void publishRefusals() {
    Emp a = h.givenEmployer();
    Emp b = h.givenEmployer();
    JobPostingId id = h.givenDraft(a);

    assertFailure(
        h.bus.send(new PublishJobPostingCommand(TestActors.employerOwner(h.newUser()), id)),
        Codes.NOT_EMPLOYER_MEMBER,
        ErrorKind.FORBIDDEN);
    assertFailure(h.publish(b, id), Codes.NOT_OWNER, ErrorKind.FORBIDDEN);
    assertFailure(
        h.publish(a, new JobPostingId(UUID.randomUUID())), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertThat(h.view(id).status()).isEqualTo("DRAFT");

    assertSuccess(h.publish(a, id));
    assertFailure(h.publish(a, id), Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);

    assertThat(h.events(JobPublished.class, id)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC07-A30 CX-06 JobPostingReader.findById: typed JobPostingId and EmployerId, partnerId null for an employer posting, searchable = ACTIVE && PUBLIC; an unknown id -> empty")
  void readerView() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);

    JobPostingView v = h.reader.findById(id).orElseThrow();

    assertThat(v.jobPostingId()).isInstanceOf(JobPostingId.class).isEqualTo(id);
    assertThat(v.employerId()).isEqualTo(e.employerId());
    assertThat(v.partnerId()).isNull();
    assertThat(v.externalJobRef()).isNull();
    assertThat(v.searchable()).isTrue();
    assertThat(h.reader.findById(new JobPostingId(UUID.randomUUID()))).isEmpty();
  }
}
