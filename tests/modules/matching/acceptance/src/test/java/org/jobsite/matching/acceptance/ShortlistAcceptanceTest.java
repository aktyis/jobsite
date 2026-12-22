package org.jobsite.matching.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertSuccess;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.acceptance.support.Fixtures;
import org.jobsite.matching.acceptance.support.MatchingHarness;
import org.jobsite.matching.application.command.AddToShortlist;
import org.jobsite.matching.application.command.RemoveFromShortlist;
import org.jobsite.matching.application.command.SetJobQualificationRequirement;
import org.jobsite.matching.application.query.CandidateCardView;
import org.jobsite.matching.application.query.GetCandidateFit;
import org.jobsite.matching.application.query.GetJobMatchSummaries;
import org.jobsite.matching.application.query.GetJobQualificationRequirement;
import org.jobsite.matching.application.query.GetShortlist;
import org.jobsite.matching.application.query.JobMatchSummary;
import org.jobsite.matching.application.query.QualificationRequirementView;
import org.jobsite.matching.application.query.ShortlistEntryView;
import org.jobsite.matching.application.query.ShortlistView;
import org.jobsite.matching.contracts.events.MatchingWeightsChanged;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.matching.domain.model.EntryOrigin;
import org.jobsite.matching.domain.model.GenderRequirement;
import org.jobsite.matching.domain.model.TaskStatus;
import org.jobsite.matching.domain.model.TaskType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S6: employer view of candidates, shortlist and qualification requirement (#15; AC-BC11-15
 * ... 28, 45; T-BC11-A05, A08, A09, A21 ... A26, A29, A30, A46, A49).
 *
 * <p>Candidates are ranked by seekers with {@code years(n)} against a job needing 100 years: the
 * match percentage is n.
 */
@Tag("BC-11")
class ShortlistAcceptanceTest {

  private final MatchingHarness h = new MatchingHarness();
  private final EmployerId employer = h.newEmployer();
  private final Actor recruiter = h.recruiter(employer);

  private JobSeekerId seekerWithYears(int years) {
    JobSeekerId s = h.newSeeker();
    h.seeker(s, Fixtures.seeker().years(years).build());
    return s;
  }

  private JobPostingId hundredYearJob() {
    JobPostingId j = h.newJob();
    h.job(j, employer, Fixtures.job().minYears(100).build());
    return j;
  }

  private ShortlistView shortlist(Actor actor, JobPostingId job) {
    return assertSuccess(h.bus.ask(new GetShortlist(actor, job)));
  }

  @Test
  @DisplayName(
      "T-BC11-A05 AC-BC11-20 AC-BC11-21 publishing a job computes matches for the 3 active seekers (the private one included, the deactivated one excluded) and generates a shortlist of the 2 visible ones: #15 carries candidateCount 2 and the employer id")
  void publishedJobGeneratesAShortlist() {
    JobSeekerId a = seekerWithYears(100);
    JobSeekerId privateOne = seekerWithYears(100);
    JobSeekerId deactivated = seekerWithYears(100);
    JobSeekerId c = seekerWithYears(100);
    h.visibility(privateOne, "PRIVATE");
    h.deactivate(deactivated);
    h.settle();

    JobPostingId job = hundredYearJob();
    h.settle();

    assertThat(h.matches.count(a)).isEqualTo(1);
    assertThat(h.matches.count(privateOne))
        .as("private seekers still get job recommendations")
        .isEqualTo(1);
    assertThat(h.matches.count(c)).isEqualTo(1);
    assertThat(h.matches.count(deactivated)).isZero();
    List<ShortlistGenerated> generated = h.published(ShortlistGenerated.class);
    assertThat(generated).isNotEmpty();
    assertThat(generated)
        .allSatisfy(e -> {
          assertThat(e.jobPostingId()).isEqualTo(job);
          assertThat(e.employerId()).isEqualTo(employer);
          assertThat(e.candidateCount()).isEqualTo(2);
        });
    assertThat(shortlist(recruiter, job).entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .containsExactly(a, c);
  }

  @Test
  @DisplayName(
      "T-BC11-A23 AC-BC11-20 with shortlist size 100 and 150 eligible candidates the shortlist holds 100 GENERATED entries in rank order (rank 1..100, ties by seeker id)")
  void shortlistIsCappedAtTheConfiguredSize() {
    List<JobSeekerId> all = new ArrayList<>();
    for (int i = 0; i < 150; i++) {
      all.add(seekerWithYears(100));
    }
    JobPostingId job = hundredYearJob();
    h.settle();

    ShortlistView view = shortlist(recruiter, job);

    List<JobSeekerId> expected =
        all.stream().sorted(Comparator.comparing(JobSeekerId::value)).limit(100).toList();
    assertThat(view.entries()).hasSize(100);
    assertThat(view.entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .containsExactlyElementsOf(expected);
    assertThat(view.entries())
        .extracting(ShortlistEntryView::origin)
        .containsOnly(EntryOrigin.GENERATED);
    assertThat(view.entries())
        .extracting(ShortlistEntryView::rankAtGeneration)
        .containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(1, 100).boxed().toList());
    assertThat(view.policyVersion()).isEqualTo(1);
    assertThat(view.activeView()).isTrue();
    assertThat(h.published(ShortlistGenerated.class))
        .allSatisfy(e -> assertThat(e.candidateCount()).isLessThanOrEqualTo(100));
    assertThat(
            h.published(ShortlistGenerated.class)
                .get(h.published(ShortlistGenerated.class).size() - 1)
                .candidateCount())
        .isEqualTo(100);
  }

  @Test
  @DisplayName(
      "T-BC11-A19 AC-BC11-17 AC-BC11-18 the ranked candidates of a job hold only candidates at or above the threshold, highest first (match 61 and 60 are listed, 59 is not), and carry their percentage")
  void rankedCandidatesRespectTheThreshold() {
    JobSeekerId s59 = seekerWithYears(59);
    JobSeekerId s60 = seekerWithYears(60);
    JobSeekerId s61 = seekerWithYears(61);
    JobPostingId job = hundredYearJob();
    h.settle();

    List<CandidateCardView> cards = h.candidates(recruiter, job);

    assertThat(cards).extracting(CandidateCardView::jobSeekerId).containsExactly(s61, s60);
    assertThat(cards).extracting(CandidateCardView::matchPercentage).containsExactly(61, 60);
    assertThat(cards).extracting(CandidateCardView::jobSeekerId).doesNotContain(s59);
  }

  @Test
  @DisplayName(
      "T-BC11-A23 AC-BC11-20 the shortlist is ranked by match descending: 90, 70, 80 give the order 90, 80, 70 with ranks 1, 2, 3")
  void shortlistRankOrder() {
    JobSeekerId s90 = seekerWithYears(90);
    JobSeekerId s70 = seekerWithYears(70);
    JobSeekerId s80 = seekerWithYears(80);
    JobPostingId job = hundredYearJob();
    h.settle();

    ShortlistView view = shortlist(recruiter, job);

    assertThat(view.entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .containsExactly(s90, s80, s70);
    assertThat(view.entries())
        .extracting(ShortlistEntryView::rankAtGeneration)
        .containsExactly(1, 2, 3);
    assertThat(view.entries())
        .extracting(e -> e.card().matchPercentage())
        .containsExactly(90, 80, 70);
  }

  @Test
  @DisplayName(
      "T-BC11-A21 AC-BC11-22 a manual add creates a MANUAL entry (also for a visible seeker below the threshold); it survives the next generation; a manual remove is remembered and the seeker is not re-added")
  void manualEntriesSurviveRegeneration() {
    JobSeekerId low = seekerWithYears(30);
    JobSeekerId strong = seekerWithYears(90);
    JobPostingId job = hundredYearJob();
    h.settle();
    assertThat(shortlist(recruiter, job).entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .containsExactly(strong);

    assertSuccess(h.bus.send(new AddToShortlist(recruiter, job, low)));

    ShortlistView afterAdd = shortlist(recruiter, job);
    assertThat(afterAdd.entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .containsExactlyInAnyOrder(strong, low);
    ShortlistEntryView manual =
        afterAdd.entries().stream()
            .filter(e -> e.jobSeekerId().equals(low))
            .findFirst()
            .orElseThrow();
    assertThat(manual.origin()).isEqualTo(EntryOrigin.MANUAL);

    JobSeekerId another = seekerWithYears(85);
    h.settle();

    ShortlistView regenerated = shortlist(recruiter, job);
    assertThat(regenerated.entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .contains(low, strong, another);
    assertThat(
            regenerated.entries().stream()
                .filter(e -> e.jobSeekerId().equals(low))
                .findFirst()
                .orElseThrow()
                .origin())
        .isEqualTo(EntryOrigin.MANUAL);

    assertSuccess(h.bus.send(new RemoveFromShortlist(recruiter, job, strong)));
    JobSeekerId yetAnother = seekerWithYears(95);
    h.settle();

    assertThat(shortlist(recruiter, job).entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .contains(yetAnother)
        .doesNotContain(strong);
  }

  @Test
  @DisplayName(
      "T-BC11-A22 AC-BC11-22 a manual add by a member of another employer is MATCHING_NOT_JOB_OWNER, by a user without employer MATCHING_NOT_EMPLOYER_MEMBER (both forbidden), for a private seeker MATCHING_CANDIDATE_NOT_FOUND, for a partner job MATCHING_JOB_HAS_NO_EMPLOYER; adding twice is MATCHING_ALREADY_ON_SHORTLIST; removing a stranger is MATCHING_NOT_ON_SHORTLIST")
  void manualAddErrors() {
    JobSeekerId visible = seekerWithYears(90);
    JobSeekerId hidden = seekerWithYears(90);
    h.visibility(hidden, "PRIVATE");
    JobPostingId job = hundredYearJob();
    JobPostingId partner = h.newJob();
    h.partnerJob(partner, Fixtures.job().minYears(100).build());
    h.settle();
    Actor otherEmployer = h.recruiter(h.newEmployer());

    assertFailure(
        h.bus.send(new AddToShortlist(otherEmployer, job, visible)),
        "MATCHING_NOT_JOB_OWNER",
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.send(new AddToShortlist(h.strangerEmployer(), job, visible)),
        "MATCHING_NOT_EMPLOYER_MEMBER",
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.send(new AddToShortlist(recruiter, job, hidden)),
        "MATCHING_CANDIDATE_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new AddToShortlist(recruiter, h.newJob(), visible)),
        "MATCHING_JOB_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    Result<Void> partnerResult = h.bus.send(new AddToShortlist(recruiter, partner, visible));
    assertFailure(partnerResult, "MATCHING_JOB_HAS_NO_EMPLOYER");

    assertSuccess(h.bus.send(new AddToShortlist(recruiter, job, visible)));
    assertFailure(
        h.bus.send(new AddToShortlist(recruiter, job, visible)), "MATCHING_ALREADY_ON_SHORTLIST");
    assertFailure(
        h.bus.send(new RemoveFromShortlist(recruiter, job, hidden)), "MATCHING_NOT_ON_SHORTLIST");
    assertFailure(
        h.bus.send(new RemoveFromShortlist(otherEmployer, job, visible)),
        "MATCHING_NOT_JOB_OWNER",
        ErrorKind.FORBIDDEN);
  }

  @Test
  @DisplayName(
      "T-BC11-A24 AC-BC11-21 a new seeker whose profile crosses the threshold for J gets a SHORTLIST task for J, enters its shortlist and #15 is published again")
  void newCrossingRegeneratesTheShortlist() {
    seekerWithYears(90);
    JobPostingId job = hundredYearJob();
    h.settle();
    int generated = h.published(ShortlistGenerated.class).size();
    long done = h.tasks.count(TaskType.SHORTLIST, TaskStatus.DONE);

    JobSeekerId fresh = seekerWithYears(99);
    h.settle();

    assertThat(h.tasks.count(TaskType.SHORTLIST, TaskStatus.DONE)).isGreaterThan(done);
    assertThat(shortlist(recruiter, job).entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .contains(fresh);
    assertThat(h.published(ShortlistGenerated.class)).hasSizeGreaterThan(generated);
    assertThat(
            h.published(ShortlistGenerated.class)
                .get(h.published(ShortlistGenerated.class).size() - 1)
                .candidateCount())
        .isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC11-A25 AC-BC11-27 AC-BC11-28 a requirement of 5 years keeps the 3-year candidate out of the ranked candidates and the shortlist, the 6-year one stays; the platform policy is unchanged and no #18 is published")
  void qualificationRequirementFiltersCandidates() {
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().minYears(1).build());
    JobSeekerId three = seekerWithYears(3);
    JobSeekerId six = seekerWithYears(6);
    h.settle();
    assertThat(h.candidateIds(recruiter, job)).containsExactlyInAnyOrder(three, six);

    assertSuccess(
        h.bus.send(new SetJobQualificationRequirement(recruiter, job, null, 5, Set.of())));
    h.settle();

    assertThat(h.candidateIds(recruiter, job)).containsExactly(six);
    assertThat(shortlist(recruiter, job).entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .containsExactly(six);
    QualificationRequirementView view =
        assertSuccess(h.bus.ask(new GetJobQualificationRequirement(recruiter, job)));
    assertThat(view.minYearsExperience()).isEqualTo(5);
    assertThat(view.minEducationLevel()).isNull();
    assertThat(view.mandatorySkillCodes()).isEmpty();
    assertThat(h.policies.load().versions()).hasSize(1);
    assertThat(h.published(MatchingWeightsChanged.class)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-A25 AC-BC11-26 AC-BC11-27 the requirement also filters by minimum education and mandatory skills; a candidate with the percentage but without the mandatory skill is not listed")
  void requirementEducationAndSkills() {
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().minYears(1).build());
    JobSeekerId qualified = h.newSeeker();
    JobSeekerId noSkill = h.newSeeker();
    JobSeekerId lowEducation = h.newSeeker();
    h.seeker(
        qualified, Fixtures.seeker().years(5).skills("S1").education(Fixtures.BACHELOR).build());
    h.seeker(noSkill, Fixtures.seeker().years(5).skills("S2").education(Fixtures.BACHELOR).build());
    h.seeker(
        lowEducation, Fixtures.seeker().years(5).skills("S1").education(Fixtures.DIPLOMA).build());
    h.settle();

    assertSuccess(
        h.bus.send(
            new SetJobQualificationRequirement(recruiter, job, "BACHELOR", null, Set.of("S1"))));
    h.settle();

    assertThat(h.candidateIds(recruiter, job)).containsExactly(qualified);
  }

  @Test
  @DisplayName(
      "T-BC11-A26 AC-BC11-26 a requirement with a retired skill code is MATCHING_INACTIVE_SKILL_CODE (validation) and stores nothing; a negative year count or an unknown education level is MATCHING_INVALID_QUALIFICATION; nobody but the owner may set it")
  void qualificationErrors() {
    JobPostingId job = hundredYearJob();
    h.taxonomy.retire("S9");

    assertFailure(
        h.bus.send(new SetJobQualificationRequirement(recruiter, job, null, null, Set.of("S9"))),
        "MATCHING_INACTIVE_SKILL_CODE",
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(new SetJobQualificationRequirement(recruiter, job, null, -1, Set.of())),
        "MATCHING_INVALID_QUALIFICATION",
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(new SetJobQualificationRequirement(recruiter, job, "WIZARD", null, Set.of())),
        "MATCHING_INVALID_QUALIFICATION",
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(
            new SetJobQualificationRequirement(
                h.recruiter(h.newEmployer()), job, null, 2, Set.of())),
        "MATCHING_NOT_JOB_OWNER",
        ErrorKind.FORBIDDEN);
    assertThat(h.qualifications.findById(job)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-A29 AC-BC11-23 AC-BC11-24 AC-BC11-25 the candidate fit shows strengths and gaps; the salary expectation only if the seeker gave one; availability is always null; a private seeker is MATCHING_CANDIDATE_NOT_FOUND")
  void candidateFit() {
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().required("S1", "S2").build());
    JobSeekerId withSalary = h.newSeeker();
    JobSeekerId withoutSalary = h.newSeeker();
    JobSeekerId hidden = h.newSeeker();
    h.seeker(withSalary, Fixtures.seeker().skills("S1").salary(3000, 4000).build());
    h.seeker(withoutSalary, Fixtures.seeker().skills("S1", "S2").build());
    h.seeker(hidden, Fixtures.seeker().skills("S1").build());
    h.visibility(hidden, "PRIVATE");
    h.settle();

    CandidateCardView a = assertSuccess(h.bus.ask(new GetCandidateFit(recruiter, job, withSalary)));
    CandidateCardView b =
        assertSuccess(h.bus.ask(new GetCandidateFit(recruiter, job, withoutSalary)));

    assertThat(a.jobSeekerId()).isEqualTo(withSalary);
    assertThat(a.matchPercentage()).isEqualTo(50);
    assertThat(a.salaryExpectation()).isNotNull();
    assertThat(a.salaryExpectation().min()).isEqualByComparingTo("3000");
    assertThat(a.gaps()).isNotEmpty();
    assertThat(a.strengths()).isNotEmpty();
    assertThat(a.availability()).isNull();
    assertThat(b.salaryExpectation()).isNull();
    assertThat(b.availability()).isNull();
    assertThat(b.matchPercentage()).isEqualTo(100);
    assertFailure(
        h.bus.ask(new GetCandidateFit(recruiter, job, hidden)),
        "MATCHING_CANDIDATE_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.ask(new GetCandidateFit(h.recruiter(h.newEmployer()), job, withSalary)),
        "MATCHING_NOT_JOB_OWNER",
        ErrorKind.FORBIDDEN);
  }

  @Test
  @DisplayName(
      "T-BC11-A30 AC-BC11-15 the dashboard summary of an employer with 2 jobs counts per job the ABOVE and visible candidates and the shortlisted ones; a private seeker is not counted")
  void jobMatchSummaries() {
    seekerWithYears(100);
    seekerWithYears(100);
    JobSeekerId hidden = seekerWithYears(100);
    h.visibility(hidden, "PRIVATE");
    JobPostingId strong = hundredYearJob();
    JobPostingId weak = h.newJob();
    h.job(weak, employer, Fixtures.job().minYears(1000).build());
    h.settle();

    List<JobMatchSummary> summaries = assertSuccess(h.bus.ask(new GetJobMatchSummaries(recruiter)));

    assertThat(summaries).hasSize(2);
    JobMatchSummary s1 =
        summaries.stream().filter(s -> s.id().equals(strong)).findFirst().orElseThrow();
    JobMatchSummary s2 =
        summaries.stream().filter(s -> s.id().equals(weak)).findFirst().orElseThrow();
    assertThat(s1.matchedCandidates()).isEqualTo(2);
    assertThat(s1.shortlisted()).isEqualTo(2);
    assertThat(s1.recommendable()).isTrue();
    assertThat(s1.activeView()).isTrue();
    assertThat(s2.matchedCandidates()).isZero();
    assertThat(s2.shortlisted()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC11-A08 AC-BC11-16 AC-BC11-41 an archived job keeps its shortlist but after the SHORTLIST_VIEW task the shortlist and the dashboard summary have activeView=false")
  void archivedJobClosesTheView() {
    seekerWithYears(100);
    JobPostingId job = hundredYearJob();
    h.settle();
    assertThat(shortlist(recruiter, job).activeView()).isTrue();

    assertThat(h.archived(job).isSuccess()).isTrue();
    h.settle();

    ShortlistView view = shortlist(recruiter, job);
    assertThat(view.activeView()).isFalse();
    assertThat(view.entries()).hasSize(1);
    List<JobMatchSummary> summaries = assertSuccess(h.bus.ask(new GetJobMatchSummaries(recruiter)));
    assertThat(summaries.get(0).activeView()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC11-A09 AC-BC11-41 a deactivated employer has two jobs with withdrawn matches and an empty candidate list for each")
  void deactivatedEmployerHasNoCandidates() {
    seekerWithYears(100);
    JobPostingId j1 = hundredYearJob();
    JobPostingId j2 = hundredYearJob();
    h.settle();
    assertThat(h.candidateIds(recruiter, j1)).hasSize(1);

    h.employerDeactivated(employer);
    h.settle();

    assertThat(h.candidateIds(recruiter, j1)).isEmpty();
    assertThat(h.candidateIds(recruiter, j2)).isEmpty();
    assertThat(h.jobViews.findById(j1).orElseThrow().recommendable()).isFalse();
    assertThat(h.jobViews.findById(j2).orElseThrow().recommendable()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC11-A46 AC-BC11-22 AC-BC11-34 a seeker who turns PRIVATE and PUBLIC again is regenerated into the shortlist of J1, but not into J2 where the employer removed the seeker by hand")
  void publicAgainReEntersGeneratedEntries() {
    JobSeekerId s = seekerWithYears(100);
    JobPostingId j1 = hundredYearJob();
    JobPostingId j2 = hundredYearJob();
    h.settle();
    assertSuccess(h.bus.send(new RemoveFromShortlist(recruiter, j2, s)));
    h.visibility(s, "PRIVATE");
    h.settle();
    assertThat(shortlist(recruiter, j1).entries()).isEmpty();
    long shortlistTasksDone = h.tasks.count(TaskType.SHORTLIST, TaskStatus.DONE);

    h.visibility(s, "PUBLIC");
    h.settle();

    assertThat(h.tasks.count(TaskType.SHORTLIST, TaskStatus.DONE))
        .isGreaterThanOrEqualTo(shortlistTasksDone + 2);
    assertThat(shortlist(recruiter, j1).entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .containsExactly(s);
    assertThat(shortlist(recruiter, j2).entries()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-A49 AC-BC11-17 AC-BC11-19 with the default configuration a seeker no #7 ever mentioned is public: the seeker appears in the ranked candidates")
  void defaultVisibilityIsPublic() {
    JobSeekerId s = seekerWithYears(100);
    JobPostingId job = hundredYearJob();
    h.settle();

    assertThat(h.seekerViews.findById(s).orElseThrow().visibleToEmployers()).isTrue();
    assertThat(h.candidateIds(recruiter, job)).containsExactly(s);
  }

  @Test
  @DisplayName(
      "T-BC11-A45 AC-BC11-45 the same candidates for a job with and without a gender requirement are ranked identically with identical percentages and strengths/gaps; a candidate card has no gender component and there is no gender entry in the insight")
  void genderRequirementDoesNotChangeTheRanking() {
    JobSeekerId a = seekerWithYears(90);
    JobSeekerId b = seekerWithYears(60);
    JobPostingId plain = hundredYearJob();
    JobPostingId female = h.newJob();
    h.job(female, employer, Fixtures.job().minYears(100).gender(GenderRequirement.FEMALE).build());
    h.settle();

    List<CandidateCardView> without = h.candidates(recruiter, plain);
    List<CandidateCardView> with = h.candidates(recruiter, female);

    assertThat(with).isEqualTo(without);
    assertThat(with).extracting(CandidateCardView::jobSeekerId).containsExactly(a, b);
    assertThat(
            java.util.Arrays.stream(CandidateCardView.class.getRecordComponents())
                .map(c -> c.getName().toLowerCase(java.util.Locale.ROOT)))
        .noneMatch(n -> n.contains("gender"));
  }
}
