package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * An upstream that fails (T-BC11-A04 at the integration level, package section 12): BC-09 for the
 * inbox handlers, BC-02 for the REST write of a qualification requirement.
 */
class UpstreamOutageIT extends MatchingIntegrationTest {

  @Test
  @DisplayName(
      "T-BC11-A04 while BC-09 throws, a #12 ends FAILED with one attempt and a last error, and stores nothing (no view, no task, no match); once BC-09 is back and the test clock is past the backoff the retry is PROCESSED and the view is there")
  void bcNineOutageFailsTheInboxRowAndStoresNothing() {
    JobSeekerId seeker = newSeeker();
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    seedJob(job, employer, 1);
    settle();
    profiles.put(seekerView(seeker, 1, 100));
    EventEnvelope<SeekerMatchingProfileUpdated> event =
        envelope(new SeekerMatchingProfileUpdated(seeker, 1));

    try {
      profiles.unavailable(true);
      deliver(CV_JOB_ANALYSIS, event);
      await(Duration.ofSeconds(30))
          .until(() -> "FAILED".equals(inboxStatus(event, ON_SEEKER_PROFILE)));

      Map<String, Object> row = inboxRow(event, ON_SEEKER_PROFILE);
      assertThat(((Number) row.get("attempts")).intValue()).isOne();
      assertThat((String) row.get("last_error")).isNotBlank();
      assertThat(
              count(
                  "SELECT count(*) FROM matching.seeker_matching_view WHERE job_seeker_id = ?",
                  seeker.value()))
          .isZero();
      assertThat(
              count(
                  "SELECT count(*) FROM matching.recalculation_task WHERE target_id = ?",
                  seeker.value()))
          .isZero();
      assertThat(
              count("SELECT count(*) FROM matching.match WHERE job_seeker_id = ?", seeker.value()))
          .isZero();
    } finally {
      profiles.unavailable(false);
    }

    try {
      clock.advance(Duration.ofMinutes(1));
      await(Duration.ofSeconds(60))
          .until(() -> "PROCESSED".equals(inboxStatus(event, ON_SEEKER_PROFILE)));
    } finally {
      clock.set(Instant.now());
    }
    settle();
    assertThat(
            count(
                "SELECT count(*) FROM matching.seeker_matching_view WHERE job_seeker_id = ? AND"
                    + " profile_version = 1",
                seeker.value()))
        .isOne();
    assertThat(count("SELECT count(*) FROM matching.match WHERE job_seeker_id = ?", seeker.value()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC11-A04 AC-BC11-26 while BC-02 throws, PUT qualification-requirement answers 503 MATCHING_UPSTREAM_UNAVAILABLE and stores nothing")
  void bcTwoOutageIsA503() throws Exception {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    UserAccountId owner = member(employer, "OWNER");
    seedJob(job, employer, 1);
    settle();

    try {
      taxonomy.unavailable(true);
      MockHttpServletResponse response =
          mvc.perform(
                  put("/api/v1/job-postings/" + job.value() + "/qualification-requirement")
                      .header(STUB_HEADER, stubUser(owner, "EMPLOYER_OWNER"))
                      .contentType(MediaType.APPLICATION_JSON)
                      .content(
                          "{\"minEducationLevel\":\"BACHELOR\",\"minYearsExperience\":5,\"mandatorySkillCodes\":[\"S1\"]}"))
              .andReturn()
              .getResponse();

      assertProblem(response, 503, "MATCHING_UPSTREAM_UNAVAILABLE");
    } finally {
      taxonomy.unavailable(false);
    }
    assertThat(
            count(
                "SELECT count(*) FROM matching.job_qualification_requirement WHERE job_posting_id"
                    + " = ?",
                job.value()))
        .isZero();
  }
}
