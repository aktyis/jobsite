package org.jobsite.applicationtracking.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jobsite.applicationtracking.application.command.ChangeApplicationStatus;
import org.jobsite.applicationtracking.application.command.OpenApplication;
import org.jobsite.applicationtracking.application.query.EmployerApplicationView;
import org.jobsite.applicationtracking.application.query.ListEmployerApplications;
import org.jobsite.applicationtracking.application.query.ListMyApplications;
import org.jobsite.applicationtracking.application.query.SeekerApplicationView;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.integration.support.ApplicationTrackingIntegrationTest;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Hidden applicants and the employer list on the real SQL: T-BC13-I12 (INV-BC13-16, INV-BC13-13),
 * A17 and A23 to A25 against PostgreSQL.
 *
 * <p>I12 as worded in the package asks for "the query plan uses ix_application_employer and
 * ix_applicant_hidden". A plan test through SQL written by the test would prove nothing about the
 * builder's query and is unstable at 1,000 rows, so it is scoped (see the trace): the index
 * definitions are asserted in {@code SchemaIT}, and here the behaviour (hidden applicants excluded)
 * and the write pattern (one visibility row per event, no application row touched) are asserted.
 */
class ApplicantVisibilityIT extends ApplicationTrackingIntegrationTest {

  private Page<EmployerApplicationView> list(
      Actor actor, JobPostingId job, ApplicationStatus status) {
    return assertSuccess(queries.ask(new ListEmployerApplications(actor, job, status, 0, 100)));
  }

  private Map<UUID, String> rowVersions() {
    return jdbc
        .sql("SELECT id, xmin::text AS x, version FROM application_tracking.application")
        .query()
        .listOfRows()
        .stream()
        .collect(
            Collectors.toMap(r -> (UUID) r.get("id"), r -> r.get("x") + "/" + r.get("version")));
  }

  @Test
  @DisplayName(
      "T-BC13-I12 AC-BC13-16 1,000 applications of 50 employers, 10 applicants hidden by #9 (3 of them at employer 0): employer 0's list has 17 of its 20 and no hidden applicant, other employers' lists are unaffected; each #9 and #48 wrote exactly one applicant_visibility row and not one application row was updated (same row version and xmin before and after); after #48 for the 3 the list has all 20")
  void hiddenApplicantsAreExcludedAndNoApplicationIsUpdated() {
    List<EmployerId> employers = new ArrayList<>();
    for (int i = 0; i < 50; i++) {
      employers.add(newEmployer());
    }
    Instant at = clock.instant();
    List<JobSeekerId> seekers = new ArrayList<>();
    for (int i = 0; i < 1000; i++) {
      JobSeekerId s = newSeeker();
      seekers.add(s);
      insertApplication(
          UUID.randomUUID(),
          s.value(),
          UUID.randomUUID(),
          employers.get(i % 50).value(),
          "SUBMITTED",
          false,
          at.minusSeconds(1000 - i));
    }
    UserAccountId owner0 = member(employers.get(0), "OWNER");
    UserAccountId owner10 = member(employers.get(10), "OWNER");
    Actor actor0 = recruiterActor(owner0);
    Actor actor10 = recruiterActor(owner10);
    assertThat(list(actor0, null, null).totalItems()).isEqualTo(20);
    Map<UUID, String> before = rowVersions();
    List<Integer> hidden = List.of(0, 50, 100, 1, 2, 3, 4, 5, 6, 7);

    for (int index : hidden) {
      clock.advance(Duration.ofSeconds(1));
      deliverAndWait(
          JOB_SEEKER_PROFILE,
          envelope(new JobSeekerDeactivated(seekers.get(index), "USER_REQUEST", false)),
          ON_DEACTIVATED);
    }

    Page<EmployerApplicationView> afterHide = list(actor0, null, null);
    assertThat(afterHide.items()).hasSize(17);
    assertThat(afterHide.totalItems()).isEqualTo(17);
    assertThat(afterHide.items().stream().map(EmployerApplicationView::jobSeekerId))
        .doesNotContain(seekers.get(0).value(), seekers.get(50).value(), seekers.get(100).value());
    assertThat(list(actor10, null, null).totalItems()).isEqualTo(20);
    assertThat(count("SELECT count(*) FROM application_tracking.applicant_visibility"))
        .isEqualTo(10);
    assertThat(count("SELECT count(*) FROM application_tracking.applicant_visibility WHERE hidden"))
        .isEqualTo(10);
    assertThat(rowVersions()).as("no application row updated by #9").isEqualTo(before);

    for (int index : List.of(0, 50, 100)) {
      clock.advance(Duration.ofSeconds(1));
      deliverAndWait(
          JOB_SEEKER_PROFILE,
          envelope(new JobSeekerReactivated(seekers.get(index), false, clock.instant())),
          ON_REACTIVATED);
    }

    assertThat(list(actor0, null, null).totalItems()).isEqualTo(20);
    assertThat(count("SELECT count(*) FROM application_tracking.applicant_visibility"))
        .as("one row per seeker, #48 updates it")
        .isEqualTo(10);
    assertThat(count("SELECT count(*) FROM application_tracking.applicant_visibility WHERE hidden"))
        .isEqualTo(7);
    assertThat(rowVersions()).as("no application row updated by #48").isEqualTo(before);
  }

  @Test
  @DisplayName(
      "T-BC13-A17 AC-BC13-08 AC-BC13-15 on the real SQL the employer list has the employer's applications only: filter by job and by status, purged applications excluded, another employer's job id gives an empty page, totalItems and paging are consistent")
  void employerListOnTheRealSql() {
    EmployerId employer = newEmployer();
    EmployerId other = newEmployer();
    JobPostingId j1 = givenJob(employer);
    JobPostingId j2 = givenJob(employer);
    JobPostingId foreign = givenJob(other);
    Actor recruiter = recruiterActor(member(employer, "RECRUITER"));
    List<ApplicationId> onJ1 = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      JobSeekerId s = newSeeker();
      givenProfile(s);
      onJ1.add(apply(s, j1));
      clock.advance(Duration.ofSeconds(1));
    }
    JobSeekerId s4 = newSeeker();
    givenProfile(s4);
    ApplicationId onJ2 = apply(s4, j2);
    JobSeekerId s5 = newSeeker();
    givenProfile(s5);
    apply(s5, foreign);
    JobSeekerId s6 = newSeeker();
    givenProfile(s6);
    ApplicationId purgedOne = apply(s6, j1);
    Application purged = applicationRepository.findById(purgedOne).orElseThrow();
    purged.purgeApplicantData(clock.instant());
    tx.executeWithoutResult(s -> applicationRepository.save(purged));
    open(onJ1.get(0), recruiter);

    assertThat(ids(list(recruiter, j1, null)))
        .containsExactlyInAnyOrder(onJ1.get(0).value(), onJ1.get(1).value(), onJ1.get(2).value());
    assertThat(ids(list(recruiter, null, null)))
        .containsExactlyInAnyOrder(
            onJ1.get(0).value(), onJ1.get(1).value(), onJ1.get(2).value(), onJ2.value());
    assertThat(ids(list(recruiter, null, ApplicationStatus.VIEWED)))
        .containsExactly(onJ1.get(0).value());
    assertThat(list(recruiter, foreign, null).items()).isEmpty();
    Page<EmployerApplicationView> p0 =
        assertSuccess(queries.ask(new ListEmployerApplications(recruiter, j1, null, 0, 2)));
    Page<EmployerApplicationView> p1 =
        assertSuccess(queries.ask(new ListEmployerApplications(recruiter, j1, null, 1, 2)));
    assertThat(p0.items()).hasSize(2);
    assertThat(p1.items()).hasSize(1);
    assertThat(p0.totalItems()).isEqualTo(3);
    assertThat(
            java.util.stream.Stream.concat(p0.items().stream(), p1.items().stream())
                .map(EmployerApplicationView::applicationId)
                .collect(Collectors.toSet()))
        .containsExactlyInAnyOrder(onJ1.get(0).value(), onJ1.get(1).value(), onJ1.get(2).value());
  }

  @Test
  @DisplayName(
      "T-BC13-A16 T-BC13-A17 slice plan S2 (newest first) on the real SQL: three applications with distinct submission times come back newest first in the seeker list and in the employer list")
  void listsAreNewestFirst() {
    EmployerId employer = newEmployer();
    JobPostingId job = givenJob(employer);
    Actor recruiter = recruiterActor(member(employer, "RECRUITER"));
    JobSeekerId seeker = newSeeker();
    Instant base = clock.instant().minusSeconds(3600);
    UUID oldest = UUID.randomUUID();
    UUID middle = UUID.randomUUID();
    UUID newest = UUID.randomUUID();
    // inserted out of order so that insertion order cannot explain the result
    insertApplication(
        middle,
        seeker.value(),
        UUID.randomUUID(),
        employer.value(),
        "SUBMITTED",
        false,
        base.plusSeconds(10));
    insertApplication(
        newest,
        seeker.value(),
        UUID.randomUUID(),
        employer.value(),
        "SUBMITTED",
        false,
        base.plusSeconds(20));
    insertApplication(
        oldest, seeker.value(), UUID.randomUUID(), employer.value(), "SUBMITTED", false, base);

    Page<SeekerApplicationView> mine =
        assertSuccess(queries.ask(new ListMyApplications(seekerActor(seeker), 0, 10)));
    Page<EmployerApplicationView> theirs = list(recruiter, null, null);

    assertThat(mine.items().stream().map(SeekerApplicationView::applicationId))
        .containsExactly(newest, middle, oldest);
    assertThat(ids(theirs).stream().filter(Set.of(oldest, middle, newest)::contains))
        .containsExactly(newest, middle, oldest);
    assertThat(job).isNotNull();
  }

  private static List<UUID> ids(Page<EmployerApplicationView> page) {
    return page.items().stream().map(EmployerApplicationView::applicationId).toList();
  }

  @Test
  @DisplayName(
      "T-BC13-A23 T-SAGA-AccountDeactivationCascade-08 AC-BC13-16 on PostgreSQL: after #9 the employer's list lacks the seeker's applications and open and ChangeApplicationStatus answer APPLICATION_TRACKING_NOT_FOUND without any change or event; after #48 they are visible and changeable again")
  void deactivationCascadeOnTheRealDatabase() {
    EmployerId employer = newEmployer();
    JobPostingId job = givenJob(employer);
    Actor recruiter = recruiterActor(member(employer, "RECRUITER"));
    JobSeekerId seeker = newSeeker();
    givenProfile(seeker);
    ApplicationId id = apply(seeker, job);
    long eventsBefore =
        count(
            "SELECT count(*) FROM application_tracking.outbox WHERE aggregate_id = ?",
            id.value().toString());
    clock.advance(Duration.ofMinutes(1));

    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new JobSeekerDeactivated(seeker, "USER_REQUEST", false)),
        ON_DEACTIVATED);

    assertThat(list(recruiter, null, null).items()).isEmpty();
    assertThat(commands.send(new OpenApplication(id, recruiter)).error().code())
        .isEqualTo("APPLICATION_TRACKING_NOT_FOUND");
    assertThat(
            commands
                .send(new ChangeApplicationStatus(id, ApplicationStatus.REJECTED, recruiter))
                .error()
                .code())
        .isEqualTo("APPLICATION_TRACKING_NOT_FOUND");
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.outbox WHERE aggregate_id = ?",
                id.value().toString()))
        .isEqualTo(eventsBefore);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE id = ? AND status ="
                    + " 'SUBMITTED'",
                id.value()))
        .isOne();

    clock.advance(Duration.ofMinutes(1));
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new JobSeekerReactivated(seeker, false, clock.instant())),
        ON_REACTIVATED);

    assertThat(ids(list(recruiter, null, null))).containsExactly(id.value());
    // package 5.2: SUBMITTED has no edge to SHORTLISTED, so the employer opens it first
    open(id, recruiter);
    change(id, ApplicationStatus.SHORTLISTED, recruiter);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE id = ? AND status ="
                    + " 'SHORTLISTED'",
                id.value()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-A24 INV-BC13-16 the changed_at guard on PostgreSQL: a #48 whose envelope is older than the #9 leaves the seeker hidden (row hidden = true, changed_at = the #9 time); an event stamped exactly changed_at is ignored too")
  void staleAndEqualEventsAreIgnored() {
    JobSeekerId seeker = newSeeker();
    Instant older = clock.instant();
    clock.advance(Duration.ofMinutes(5));
    Instant hiddenAt = clock.instant();
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelopeAt(hiddenAt, new JobSeekerDeactivated(seeker, "USER_REQUEST", false)),
        ON_DEACTIVATED);

    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelopeAt(older, new JobSeekerReactivated(seeker, false, older)),
        ON_REACTIVATED);
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelopeAt(hiddenAt, new JobSeekerReactivated(seeker, false, hiddenAt)),
        ON_REACTIVATED);

    Map<String, Object> row =
        jdbc.sql(
                "SELECT hidden, changed_at FROM application_tracking.applicant_visibility WHERE"
                    + " job_seeker_id = ?")
            .param(1, seeker.value())
            .query()
            .singleRow();
    assertThat(row.get("hidden")).isEqualTo(true);
    assertThat(((java.sql.Timestamp) row.get("changed_at")).toInstant()).isEqualTo(hiddenAt);
  }

  @Test
  @DisplayName(
      "T-BC13-A25 INV-BC13-16 a hidden seeker's application is still closed by the worker (#41 published with the seeker's id), and the seeker still sees it through the seeker list")
  void closureIsUnaffectedByHiding() {
    EmployerId employer = newEmployer();
    JobPostingId job = givenJob(employer);
    JobSeekerId seeker = newSeeker();
    givenProfile(seeker);
    ApplicationId id = apply(seeker, job);
    clock.advance(Duration.ofMinutes(1));
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new JobSeekerDeactivated(seeker, "USER_REQUEST", false)),
        ON_DEACTIVATED);
    deliverAndWait(
        JOB_POSTING,
        envelope(
            new org.jobsite.jobposting.contracts.events.JobSuspended(
                job,
                org.jobsite.jobposting.contracts.events.JobSuspensionReason.POLICY_VIOLATION,
                new org.jobsite.buildingblocks.sharedkernel.AdminId(UUID.randomUUID()))),
        ON_JOB_SUSPENDED);

    runClosure();

    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE id = ? AND status ="
                    + " 'CLOSED'",
                id.value()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.outbox WHERE event_type ="
                    + " 'ApplicationStatusChanged' AND aggregate_id = ? AND payload->>'newStatus' ="
                    + " 'CLOSED' AND payload->>'jobSeekerId' = ?",
                id.value().toString(),
                seeker.value().toString()))
        .isOne();
  }
}
