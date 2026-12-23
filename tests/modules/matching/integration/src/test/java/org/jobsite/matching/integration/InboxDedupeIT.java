package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobposting.contracts.events.JobPaused;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T-BC11-I06 (K-60): the kernel inbox runs a handler once per event id. */
class InboxDedupeIT extends MatchingIntegrationTest {

  @Test
  @DisplayName(
      "T-BC11-I06 the same JobPaused (#25) envelope delivered twice leaves one inbox row for matching.OnJobPaused, PROCESSED after one attempt, and the job is withdrawn once")
  void sameEnvelopeTwiceRunsOnce() {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    JobSeekerId seeker = newSeeker();
    seedJob(job, employer, 1);
    seedSeeker(seeker, 100);
    settle();
    assertThat(
            count(
                "SELECT count(*) FROM matching.match WHERE job_seeker_id = ? AND state = 'ABOVE_THRESHOLD'",
                seeker.value()))
        .isOne();
    EventEnvelope<JobPaused> paused = envelope(new JobPaused(job));

    deliver(JOB_POSTING, paused);
    deliver(JOB_POSTING, paused);
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus(paused, ON_JOB_PAUSED)));
    awaitQuiet();
    settle();

    assertThat(
            count(
                "SELECT count(*) FROM matching.inbox WHERE event_id = ? AND handler_name = ?",
                paused.eventId(),
                ON_JOB_PAUSED))
        .isOne();
    assertThat(((Number) inboxRow(paused, ON_JOB_PAUSED).get("attempts")).intValue()).isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM matching.match WHERE job_posting_id = ? AND state ="
                    + " 'WITHDRAWN'",
                job.value()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM matching.job_matching_view WHERE job_posting_id = ? AND NOT"
                    + " status_recommendable",
                job.value()))
        .isOne();
  }
}
