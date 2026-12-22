package org.jobsite.matching.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.acceptance.support.Fixtures;
import org.jobsite.matching.acceptance.support.MatchingHarness;
import org.jobsite.matching.application.command.AddCandidateToTalentPool;
import org.jobsite.matching.application.command.AddToShortlist;
import org.jobsite.matching.application.command.CleanUpSeekerMemberships;
import org.jobsite.matching.application.command.RemoveCandidateFromTalentPool;
import org.jobsite.matching.application.command.SearchCandidates;
import org.jobsite.matching.application.query.CandidateCardView;
import org.jobsite.matching.application.query.GetShortlist;
import org.jobsite.matching.application.query.GetTalentPool;
import org.jobsite.matching.application.query.ShortlistEntryView;
import org.jobsite.matching.contracts.events.CandidateAddedToTalentPool;
import org.jobsite.matching.contracts.events.CandidateSearchPerformed;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.TaskStatus;
import org.jobsite.matching.domain.model.TaskType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7: talent pool, candidate search and seeker-state cascades (#17, #52; AC-BC11-11, 19, 29,
 * 30, 31, 32, 33, 34, 42; T-BC11-A10, A11, A27, A28, A38, A41, A42, A45).
 */
@Tag("BC-11")
class TalentPoolSearchAcceptanceTest {

  private final MatchingHarness h = new MatchingHarness();
  private final EmployerId employer = h.newEmployer();
  private final Actor recruiter = h.recruiter(employer);

  private JobSeekerId seeker(String... skills) {
    JobSeekerId s = h.newSeeker();
    h.seeker(s, Fixtures.seeker().skills(skills).years(100).build());
    return s;
  }

  private Page<CandidateCardView> pool(Actor actor) {
    return assertSuccess(h.bus.ask(new GetTalentPool(actor, 0, 50)));
  }

  private static SearchCandidates search(
      Actor actor, Set<String> skills, String availability, JobPostingId forJob, int size) {
    return new SearchCandidates(
        actor, skills, null, Set.of(), null, Set.of(), availability, forJob, 0, size);
  }

  @Test
  @DisplayName(
      "T-BC11-A27 AC-BC11-32 AC-BC11-33 adding to the talent pool publishes #17 (talentPoolId = employer id); a user of another employer sees only its own, empty, pool; duplicates, private seekers and non-members are rejected")
  void talentPoolBasics() {
    JobSeekerId s = seeker("S1");
    JobSeekerId hidden = seeker("S1");
    h.visibility(hidden, "PRIVATE");
    Actor other = h.recruiter(h.newEmployer());

    assertSuccess(h.bus.send(new AddCandidateToTalentPool(recruiter, s)));

    List<CandidateAddedToTalentPool> events = h.published(CandidateAddedToTalentPool.class);
    assertThat(events).hasSize(1);
    assertThat(events.get(0).talentPoolId()).isEqualTo(employer.value());
    assertThat(events.get(0).employerId()).isEqualTo(employer);
    assertThat(events.get(0).jobSeekerId()).isEqualTo(s);
    assertThat(events.get(0).aggregateId()).isEqualTo(employer.toString());
    assertThat(pool(recruiter).items())
        .extracting(CandidateCardView::jobSeekerId)
        .containsExactly(s);
    assertThat(pool(other).items()).isEmpty();
    assertFailure(
        h.bus.send(new AddCandidateToTalentPool(recruiter, s)), "MATCHING_ALREADY_IN_TALENT_POOL");
    assertFailure(
        h.bus.send(new AddCandidateToTalentPool(recruiter, hidden)),
        "MATCHING_CANDIDATE_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new AddCandidateToTalentPool(h.strangerEmployer(), s)),
        "MATCHING_NOT_EMPLOYER_MEMBER",
        ErrorKind.FORBIDDEN);
    assertThat(h.published(CandidateAddedToTalentPool.class)).hasSize(1);

    assertSuccess(h.bus.send(new RemoveCandidateFromTalentPool(recruiter, s)));
    assertThat(pool(recruiter).items()).isEmpty();
    assertFailure(
        h.bus.send(new RemoveCandidateFromTalentPool(recruiter, s)), "MATCHING_NOT_IN_TALENT_POOL");
  }

  @Test
  @DisplayName(
      "T-BC11-A28 AC-BC11-19 AC-BC11-29 AC-BC11-30 a skill search returns only public, active seekers; the card has no name or contact component")
  void searchReturnsVisibleActiveSeekersOnly() {
    JobSeekerId visible = seeker("S1");
    JobSeekerId hidden = seeker("S1");
    JobSeekerId gone = seeker("S1");
    seeker("S2");
    h.visibility(hidden, "PRIVATE");
    h.deactivate(gone);
    h.settle();

    Page<CandidateCardView> result =
        assertSuccess(h.bus.send(search(recruiter, Set.of("S1"), null, null, 10)));

    assertThat(result.items()).extracting(CandidateCardView::jobSeekerId).containsExactly(visible);
    assertThat(result.totalItems()).isEqualTo(1);
    assertThat(
            java.util.Arrays.stream(CandidateCardView.class.getRecordComponents())
                .map(c -> c.getName().toLowerCase(Locale.ROOT)))
        .noneMatch(n ->
            n.contains("name")
                || n.contains("email")
                || n.contains("phone")
                || n.contains("contact"));
    assertThat(result.items().get(0).skillCodes()).containsExactly("S1");
  }

  @Test
  @DisplayName(
      "T-BC11-A41 AC-BC11-31 a search with skills {S2, S1} for a job of the employer with 3 hits and page size 2 returns 2 cards and publishes exactly one #52 with the sorted skills, 3 results and the employer as aggregate")
  void searchPublishesOneActivityEvent() {
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().scoring(80).build());
    JobSeekerId a = seeker("S1", "S2");
    JobSeekerId b = seeker("S1", "S2");
    JobSeekerId c = seeker("S1", "S2");
    h.settle();

    Page<CandidateCardView> page =
        assertSuccess(h.bus.send(search(recruiter, Set.of("S2", "S1"), null, job, 2)));

    assertThat(page.items()).hasSize(2);
    assertThat(page.totalItems()).isEqualTo(3);
    assertThat(page.items()).extracting(CandidateCardView::jobSeekerId).containsExactly(a, b);
    assertThat(page.items()).extracting(CandidateCardView::matchPercentage).containsOnly(80);
    assertThat(c).isNotNull();
    List<CandidateSearchPerformed> events = h.published(CandidateSearchPerformed.class);
    assertThat(events).hasSize(1);
    CandidateSearchPerformed e = events.get(0);
    assertThat(e.employerId()).isEqualTo(employer);
    assertThat(e.searchedBy()).isEqualTo(recruiter.userAccountId());
    assertThat(e.jobPostingId()).isEqualTo(job);
    assertThat(e.skillCodes()).containsExactly("S1", "S2");
    assertThat(e.resultCount()).isEqualTo(3);
    assertThat(e.aggregateId()).isEqualTo(employer.toString());
  }

  @Test
  @DisplayName(
      "T-BC11-A42 AC-BC11-29 AC-BC11-31 INV-BC11-34 zero hits still publish one #52 with resultCount 0; availability (MATCHING_AVAILABILITY_NOT_SUPPORTED), no filter (MATCHING_INVALID_SEARCH_CRITERIA), a non-member and a job of another employer publish none")
  void searchEventRules() {
    seeker("S1");
    JobPostingId othersJob = h.newJob();
    h.job(othersJob, h.newEmployer(), Fixtures.job().scoring(80).build());

    assertThat(assertSuccess(h.bus.send(search(recruiter, Set.of("S9"), null, null, 10))).items())
        .isEmpty();
    assertThat(h.published(CandidateSearchPerformed.class)).hasSize(1);
    assertThat(h.published(CandidateSearchPerformed.class).get(0).resultCount()).isZero();
    assertThat(h.published(CandidateSearchPerformed.class).get(0).jobPostingId()).isNull();

    assertFailure(
        h.bus.send(search(recruiter, Set.of("S1"), "IMMEDIATE", null, 10)),
        "MATCHING_AVAILABILITY_NOT_SUPPORTED",
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(search(recruiter, Set.of(), null, null, 10)),
        "MATCHING_INVALID_SEARCH_CRITERIA",
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(search(h.strangerEmployer(), Set.of("S1"), null, null, 10)),
        "MATCHING_NOT_EMPLOYER_MEMBER",
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.send(search(recruiter, Set.of("S1"), null, othersJob, 10)),
        "MATCHING_NOT_JOB_OWNER",
        ErrorKind.FORBIDDEN);

    assertThat(h.published(CandidateSearchPerformed.class)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC11-A10 AC-BC11-11 a deactivated seeker (on 2 shortlists and 1 talent pool) has all matches WITHDRAWN; after the cleanup it is on no shortlist, the pool keeps the member but hides it, and the recommendations are empty")
  void deactivationCascades() {
    JobPostingId j1 = h.newJob();
    JobPostingId j2 = h.newJob();
    h.job(j1, employer, Fixtures.job().scoring(80).build());
    h.job(j2, employer, Fixtures.job().scoring(70).build());
    JobSeekerId s = seeker("S1");
    h.settle();
    assertSuccess(h.bus.send(new AddCandidateToTalentPool(recruiter, s)));
    assertThat(h.shortlists.findContaining(s)).hasSize(2);

    assertThat(h.deactivate(s).isSuccess()).isTrue();
    h.settle();

    assertThat(h.match(s, j1).state()).isEqualTo(MatchState.WITHDRAWN);
    assertThat(h.match(s, j2).state()).isEqualTo(MatchState.WITHDRAWN);
    assertThat(h.shortlists.findContaining(s)).isEmpty();
    assertThat(h.talentPools.findById(employer).members())
        .extracting(m -> m.jobSeekerId())
        .containsExactly(s);
    assertThat(pool(recruiter).items()).isEmpty();
    assertThat(h.recommended(s)).isEmpty();
    assertThat(h.candidateIds(recruiter, j1)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-A11 AC-BC11-34 PRIVATE hides the seeker from candidates and search at once (before any task ran), the cleanup then removes it from shortlists and pools, and the job recommendations of the seeker continue")
  void privateVisibilityCascades() {
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().scoring(80).build());
    JobSeekerId s = seeker("S1");
    h.settle();
    assertSuccess(h.bus.send(new AddCandidateToTalentPool(recruiter, s)));
    assertThat(h.candidateIds(recruiter, job)).containsExactly(s);

    assertThat(h.visibility(s, "PRIVATE").isSuccess()).isTrue();

    assertThat(h.candidateIds(recruiter, job)).as("read-time filter").isEmpty();
    assertThat(assertSuccess(h.bus.send(search(recruiter, Set.of("S1"), null, null, 10))).items())
        .isEmpty();
    assertThat(pool(recruiter).items()).isEmpty();

    h.settle();

    assertThat(h.shortlists.findContaining(s)).isEmpty();
    assertThat(h.talentPools.findContaining(s)).isEmpty();
    assertThat(h.recommendedIds(s)).containsExactly(job);
    assertThat(h.match(s, job).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
  }

  @Test
  @DisplayName(
      "T-BC11-A38 AC-BC11-42 reactivation after deactivation recalculates the 2 withdrawn matches (80 ABOVE with a new #14, 50 BELOW), enqueues a SHORTLIST task for the ABOVE job, shows the seeker in the talent pool again and gives recommendations")
  void reactivationRestoresEverything() {
    JobPostingId high = h.newJob();
    JobPostingId low = h.newJob();
    h.job(high, employer, Fixtures.job().scoring(80).build());
    h.job(low, employer, Fixtures.job().scoring(50).build());
    JobSeekerId s = seeker();
    h.settle();
    assertSuccess(h.bus.send(new AddCandidateToTalentPool(recruiter, s)));
    h.deactivate(s);
    h.settle();
    assertThat(h.match(s, high).state()).isEqualTo(MatchState.WITHDRAWN);
    int generated = h.published(MatchGenerated.class).size();
    long shortlistDone = h.tasks.count(TaskType.SHORTLIST, TaskStatus.DONE);

    assertThat(h.reactivate(s).isSuccess()).isTrue();
    assertThat(h.seekerViews.findById(s).orElseThrow().active()).isTrue();
    h.settle();

    assertThat(h.match(s, high).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(h.match(s, low).state()).isEqualTo(MatchState.BELOW_THRESHOLD);
    assertThat(h.published(MatchGenerated.class)).hasSize(generated + 1);
    assertThat(h.tasks.count(TaskType.SHORTLIST, TaskStatus.DONE)).isGreaterThan(shortlistDone);
    assertThat(h.shortlists.findContaining(s)).extracting(x -> x.id()).containsExactly(high);
    assertThat(pool(recruiter).items())
        .extracting(CandidateCardView::jobSeekerId)
        .containsExactly(s);
    assertThat(h.recommendedIds(s)).containsExactly(high);
  }

  @Test
  @DisplayName(
      "T-BC11-A45 AC-BC11-34 INV-BC11-35 a seeker on 2 shortlists and 1 talent pool is cleaned up one aggregate per execution: CleanUpSeekerMemberships returns true, true, false, false (true = more aggregates remain, package 10.1) and each of the first three saves exactly one aggregate; the queued task then finds nothing to do")
  void cleanupSavesOneAggregatePerTransaction() {
    JobPostingId j1 = h.newJob();
    JobPostingId j2 = h.newJob();
    h.job(j1, employer, Fixtures.job().scoring(80).build());
    h.job(j2, employer, Fixtures.job().scoring(70).build());
    JobSeekerId s = seeker("S1");
    h.settle();
    assertSuccess(h.bus.send(new AddCandidateToTalentPool(recruiter, s)));
    h.visibility(s, "PRIVATE");

    int[] saves = new int[1];
    boolean[] results = new boolean[4];
    for (int i = 0; i < 4; i++) {
      int before = h.shortlists.saveCount() + h.talentPools.saveCount();
      results[i] = assertSuccess(h.bus.send(new CleanUpSeekerMemberships(s)));
      saves[0] = h.shortlists.saveCount() + h.talentPools.saveCount() - before;
      assertThat(saves[0]).as("saves in execution %d", i + 1).isEqualTo(i < 3 ? 1 : 0);
    }
    assertThat(results).containsExactly(true, true, false, false);
    assertThat(h.shortlists.findContaining(s)).isEmpty();
    assertThat(h.talentPools.findContaining(s)).isEmpty();

    h.settle();

    assertThat(h.tasks.pendingFor(TaskType.SEEKER_CLEANUP, s.value())).isEmpty();
    assertThat(h.tasks.count(TaskType.SEEKER_CLEANUP, TaskStatus.FAILED)).isZero();
  }

  @Test
  @DisplayName(
      "T-BC11-A11 AC-BC11-34 the shortlist entry of a seeker added manually is also cleaned up on PRIVATE (manual entries are removed too), without remembering the seeker as manually removed")
  void manualEntriesAreCleanedUpToo() {
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().minYears(1000).build());
    JobSeekerId s = seeker("S1");
    h.settle();
    assertSuccess(h.bus.send(new AddToShortlist(recruiter, job, s)));
    assertThat(assertSuccess(h.bus.ask(new GetShortlist(recruiter, job))).entries())
        .extracting(ShortlistEntryView::jobSeekerId)
        .containsExactly(s);

    h.visibility(s, "PRIVATE");
    h.settle();

    assertThat(assertSuccess(h.bus.ask(new GetShortlist(recruiter, job))).entries()).isEmpty();
    assertThat(h.shortlists.findFirstContaining(s)).isEmpty();
  }
}
