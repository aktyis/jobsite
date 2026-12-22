package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.events.JobPreferencesChanged;
import org.jobsite.jobseekerprofile.contracts.events.PreferencesPayload;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.repository.MatchRepository;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The recalculation engine on the real database: T-BC11-I02 (match), I07, I10, I15 (INV-BC11-35).
 */
class RecalculationIT extends MatchingIntegrationTest {

  @Autowired MatchRepository matches;

  @Test
  @DisplayName(
      "T-BC11-I02 a computed match reloads equal and carries its stamp (policy version, seeker profile version, preference revision 0, job profile version); a #6 raises the stamp's preference revision to 1 after the next recalculation")
  void matchRoundTripWithStamp() {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    JobSeekerId seeker = newSeeker();
    seedJob(job, employer, 80);
    seedSeeker(seeker, 100);
    settle();
    int activePolicy =
        (int) count("SELECT number FROM matching.matching_policy_version WHERE status = 'ACTIVE'");

    Match match = matches.findById(new MatchId(seeker, job)).orElseThrow();

    assertThat(match.score().overall()).isEqualTo(100);
    assertThat(match.state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(match.computedWith().policyVersion().value()).isEqualTo(activePolicy);
    assertThat(match.computedWith().seekerProfileVersion()).isEqualTo(1);
    assertThat(match.computedWith().preferenceRevision()).isZero();
    assertThat(match.computedWith().jobProfileVersion()).isEqualTo(1);
    Map<String, Object> row =
        jdbc.sql(
                "SELECT overall_score, state, policy_version, seeker_profile_version,"
                    + " preference_revision, job_profile_version FROM matching.match WHERE"
                    + " job_seeker_id = ? AND job_posting_id = ?")
            .param(1, seeker.value())
            .param(2, job.value())
            .query()
            .singleRow();
    assertThat(((Number) row.get("overall_score")).intValue()).isEqualTo(100);
    assertThat(row.get("state")).isEqualTo("ABOVE_THRESHOLD");
    assertThat(((Number) row.get("preference_revision")).intValue()).isZero();
    assertThat(matches.findById(new MatchId(seeker, job)).orElseThrow().score())
        .isEqualTo(match.score());

    var envelope =
        envelope(
            new JobPreferencesChanged(
                seeker, new PreferencesPayload(List.of(), List.of(), List.of(), null, List.of())));
    deliverAndWait(JOB_SEEKER_PROFILE, envelope, ON_PREFERENCES);
    settle();

    assertThat(
            matches
                .findById(new MatchId(seeker, job))
                .orElseThrow()
                .computedWith()
                .preferenceRevision())
        .isEqualTo(1);
    assertThat(
            count(
                "SELECT preference_revision FROM matching.match WHERE job_seeker_id = ?",
                seeker.value()))
        .isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC11-I07 findAboveThresholdByJob with 500 matches (seekers with 1..100 years, 5 per score, against a job needing 100 years): only the 205 ABOVE matches in score order, paged without gaps")
  void aboveThresholdByJobIsRankedAndPaged() {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    for (int i = 0; i < 500; i++) {
      seedSeekerNoWait(seekerView(newSeeker(), 1, 1 + (i % 100)));
    }
    awaitSeekerViews(500, Duration.ofSeconds(120));
    settle();
    seedJob(job, employer, 100);
    settle();
    assertThat(count("SELECT count(*) FROM matching.match WHERE job_posting_id = ?", job.value()))
        .isEqualTo(500);

    List<Match> all = matches.findAboveThresholdByJob(job, 0, 500);
    List<Match> firstPage = matches.findAboveThresholdByJob(job, 0, 50);
    List<Match> secondPage = matches.findAboveThresholdByJob(job, 50, 50);

    assertThat(all).hasSize(205);
    assertThat(all).allSatisfy(m -> assertThat(m.state()).isEqualTo(MatchState.ABOVE_THRESHOLD));
    List<Integer> scores = all.stream().map(m -> m.score().overall()).toList();
    assertThat(scores).isSortedAccordingTo(java.util.Comparator.reverseOrder());
    assertThat(scores.get(0)).isEqualTo(100);
    assertThat(scores.get(scores.size() - 1)).isEqualTo(60);
    List<Integer> paged =
        new ArrayList<>(firstPage.stream().map(m -> m.score().overall()).toList());
    paged.addAll(secondPage.stream().map(m -> m.score().overall()).toList());
    assertThat(paged).isEqualTo(scores.subList(0, 100));
  }

  @Test
  @DisplayName(
      "T-BC11-I10 five #12 for one seeker while its SEEKER task is pending leave exactly one pending SEEKER task row (debounce)")
  void pendingTasksAreDebounced() {
    JobSeekerId seeker = newSeeker();
    for (int version = 1; version <= 5; version++) {
      seedSeeker(seekerView(seeker, version, 10 + version));
    }

    assertThat(
            count(
                "SELECT count(*) FROM matching.recalculation_task WHERE task_type = 'SEEKER' AND"
                    + " target_id = ? AND status = 'PENDING'",
                seeker.value()))
        .isOne();

    settle();
    assertThat(
            count(
                "SELECT count(*) FROM matching.recalculation_task WHERE task_type = 'SEEKER' AND"
                    + " target_id = ? AND status = 'PENDING'",
                seeker.value()))
        .isZero();
  }

  @Test
  @DisplayName(
      "T-BC11-I15 INV-BC11-35 a seeker with 450 recommendable jobs is recalculated in 3 committed transactions of at most 200 match writes each (trigger log of txid_current per written match), and every match ends ABOVE_THRESHOLD with the same score a single pass gives")
  void recalculationIsChunkedIntoTransactions() {
    EmployerId employer = newEmployer();
    for (int i = 0; i < 450; i++) {
      seedJobNoWait(newJob(), employer, 1);
    }
    awaitJobViews(450, Duration.ofSeconds(120));
    settle();
    JobSeekerId seeker = newSeeker();
    jdbc.sql("CREATE TABLE matching.it_txlog (txid bigint, seeker uuid, job uuid)").update();
    jdbc.sql(
            "CREATE FUNCTION matching.it_log_tx() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN"
                + " INSERT INTO matching.it_txlog VALUES (txid_current(), NEW.job_seeker_id,"
                + " NEW.job_posting_id); RETURN NEW; END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER it_log_tx AFTER INSERT OR UPDATE ON matching.match FOR EACH ROW"
                + " EXECUTE FUNCTION matching.it_log_tx()")
        .update();
    try {
      seedSeeker(seeker, 100);
      settle();

      List<Map<String, Object>> perTx =
          jdbc.sql(
                  "SELECT txid, count(DISTINCT job) AS jobs FROM matching.it_txlog WHERE seeker = ?"
                      + " GROUP BY txid ORDER BY txid")
              .param(1, seeker.value())
              .query()
              .listOfRows();
      assertThat(perTx).hasSize(3);
      assertThat(perTx)
          .allSatisfy(
              r -> assertThat(((Number) r.get("jobs")).intValue()).isLessThanOrEqualTo(200));
      assertThat(perTx.stream().mapToInt(r -> ((Number) r.get("jobs")).intValue()).sum())
          .isEqualTo(450);
    } finally {
      jdbc.sql("DROP TRIGGER IF EXISTS it_log_tx ON matching.match").update();
      jdbc.sql("DROP FUNCTION IF EXISTS matching.it_log_tx()").update();
      jdbc.sql("DROP TABLE IF EXISTS matching.it_txlog").update();
    }

    assertThat(count("SELECT count(*) FROM matching.match WHERE job_seeker_id = ?", seeker.value()))
        .isEqualTo(450);
    assertThat(
            count(
                "SELECT count(*) FROM matching.match WHERE job_seeker_id = ? AND state ="
                    + " 'ABOVE_THRESHOLD' AND overall_score = 100",
                seeker.value()))
        .isEqualTo(450);
  }

  @Test
  @DisplayName(
      "T-BC11-I07 AC-BC11-21 a changed job profile (#13, version 2, now needing far more experience than the candidate has) regenerates the shortlist: the generated entry is gone and the match is BELOW_THRESHOLD")
  void changedJobProfileRegeneratesTheShortlist() {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    JobSeekerId seeker = newSeeker();
    seedJob(job, employer, 1);
    seedSeeker(seeker, 100);
    settle();
    assertThat(
            count(
                "SELECT count(*) FROM matching.shortlist_entry WHERE job_posting_id = ?",
                job.value()))
        .as("pre-state: the candidate is on the shortlist")
        .isOne();

    profiles.put(jobView(job, employer, 2, 1000));
    deliverAndWait(
        CV_JOB_ANALYSIS,
        envelope(
            new org.jobsite.cvjobanalysis.contracts.events.JobRequirementProfileUpdated(job, 2)),
        ON_JOB_PROFILE);
    settle();

    assertThat(
            count(
                "SELECT count(*) FROM matching.shortlist_entry WHERE job_posting_id = ?",
                job.value()))
        .isZero();
    assertThat(
            jdbc.sql(
                    "SELECT state FROM matching.match WHERE job_seeker_id = ? AND job_posting_id"
                        + " = ?")
                .param(1, seeker.value())
                .param(2, job.value())
                .query(String.class)
                .single())
        .isEqualTo("BELOW_THRESHOLD");
  }

  @Test
  @DisplayName(
      "T-BC11-I07 AC-BC11-37 a #12 that arrives after a policy adjustment, while the ALL re-rank task has not run yet, is computed with the new policy version at once, and the existing match moves to it only when the ALL task has run")
  void newComputationsUseTheNewPolicyImmediately() {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    JobSeekerId existing = newSeeker();
    JobSeekerId late = newSeeker();
    seedJob(job, employer, 1);
    seedSeeker(existing, 100);
    settle();
    long old = count("SELECT number FROM matching.matching_policy_version WHERE status = 'ACTIVE'");

    var adjusted = adjustPolicy(seedWeights(), 50, "it fresh");
    assertThat(adjusted.isSuccess()).isTrue();
    long fresh = adjusted.value().value();
    assertThat(fresh).isGreaterThan(old);
    awaitOwnWeightsHandled();
    assertThat(
            count(
                "SELECT count(*) FROM matching.recalculation_task WHERE task_type = 'ALL' AND"
                    + " status = 'PENDING'"))
        .as("pre-state: the re-rank task is waiting")
        .isOne();
    jdbc.sql(
            "UPDATE matching.recalculation_task SET available_at = now() + interval '1 day' WHERE"
                + " task_type = 'ALL' AND status = 'PENDING'")
        .update();
    try {
      seedSeeker(late, 100);
      worker.runUntilIdle();

      assertThat(
              count(
                  "SELECT policy_version FROM matching.match WHERE job_seeker_id = ?",
                  late.value()))
          .isEqualTo(fresh);
      assertThat(
              count(
                  "SELECT policy_version FROM matching.match WHERE job_seeker_id = ?",
                  existing.value()))
          .as("the ALL task has not run")
          .isEqualTo(old);
    } finally {
      jdbc.sql(
              "UPDATE matching.recalculation_task SET available_at = now() WHERE task_type ="
                  + " 'ALL' AND status = 'PENDING'")
          .update();
      settle();
    }
    assertThat(
            count(
                "SELECT policy_version FROM matching.match WHERE job_seeker_id = ?",
                existing.value()))
        .isEqualTo(fresh);
  }
}
