package org.jobsite.jobdiscovery.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.application.command.ToggleSavedJob;
import org.jobsite.jobdiscovery.domain.model.ToggleResult;
import org.jobsite.jobdiscovery.integration.support.JobDiscoveryIntegrationTest;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/** T-BC12-I02, T-BC12-I08, AC-BC12-06, AC-BC12-07, AC-BC12-23..25 on the real stack. */
class InterestedListIT extends JobDiscoveryIntegrationTest {

  private final JobSeekerId seeker = newSeeker();

  private String toggleUrl(JobPostingId job) {
    return API + "/interested-list/jobs/" + job.value() + "/toggle";
  }

  @Test
  @DisplayName(
      "T-BC12-I02 / AC-BC12-25: an ADD commits the saved_job row and the JobSaved outbox row together;"
          + " a removal writes no event")
  void toggleCommitsRowAndOutboxTogether() throws Exception {
    JobPostingId job = publish(posting(newJob()));

    assertThat(assertSuccess(commands.send(new ToggleSavedJob(seeker, job))))
        .isEqualTo(ToggleResult.ADDED);

    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_job WHERE job_seeker_id = ?",
                seeker.value()))
        .isEqualTo(1);
    assertThat(outboxCount("JobSaved", seeker.toString())).isEqualTo(1);
    JsonNode payload = latestOutboxPayload("JobSaved", seeker.toString());
    assertThat(payload.path("jobPostingId").asText()).isEqualTo(job.value().toString());

    assertThat(assertSuccess(commands.send(new ToggleSavedJob(seeker, job))))
        .isEqualTo(ToggleResult.REMOVED);
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_job WHERE job_seeker_id = ?",
                seeker.value()))
        .isZero();
    assertThat(outboxCount("JobSaved", seeker.toString())).isEqualTo(1);
  }

  @Test
  @DisplayName("T-BC12-I02: when the outbox insert fails the saved_job row is rolled back too")
  void rollbackWritesNeither() throws Exception {
    JobPostingId job = publish(posting(newJob()));
    Runnable undo = failOutboxInsert("JobSaved", seeker.toString());
    try {
      assertThatThrownBy(() -> commands.send(new ToggleSavedJob(seeker, job)))
          .isInstanceOf(RuntimeException.class);
    } finally {
      undo.run();
    }

    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_job WHERE job_seeker_id = ?",
                seeker.value()))
        .isZero();
    assertThat(outboxCount("JobSaved", seeker.toString())).isZero();
  }

  @Test
  @DisplayName(
      "T-BC12-I08 / AC-BC12-06: every protected endpoint answers a guest with 401 problem+json"
          + " COMMON_UNAUTHENTICATED; a logged-in employer gets 403")
  void guestsGet401() throws Exception {
    String json =
        "{\"name\":\"n\",\"criteria\":{\"governorates\":[\"PS-RBH\"]},\"alertEnabled\":true,\"alertDelivery\":\"IMMEDIATE\"}";
    UUID someId = UUID.randomUUID();

    assertProblem(call(post(toggleUrl(newJob())), null), 401, "COMMON_UNAUTHENTICATED");
    assertProblem(call(get(API + "/interested-list"), null), 401, "COMMON_UNAUTHENTICATED");
    assertProblem(call(get(API + "/saved-searches"), null), 401, "COMMON_UNAUTHENTICATED");
    assertProblem(
        call(
            post(API + "/saved-searches").contentType(MediaType.APPLICATION_JSON).content(json),
            null),
        401,
        "COMMON_UNAUTHENTICATED");
    assertProblem(
        call(
            put(API + "/saved-searches/" + someId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .header("If-Match", "0"),
            null),
        401,
        "COMMON_UNAUTHENTICATED");
    assertProblem(
        call(delete(API + "/saved-searches/" + someId), null), 401, "COMMON_UNAUTHENTICATED");

    assertThat(call(post(toggleUrl(newJob())), employerStub()).getStatus()).isEqualTo(403);
    assertThat(call(get(API + "/interested-list"), employerStub()).getStatus()).isEqualTo(403);
  }

  @Test
  @DisplayName(
      "AC-BC12-23 / AC-BC12-07 / AC-BC12-24: the toggle endpoint answers {saved}, is repeatable, refuses a"
          + " non-searchable job with 409, and the list marks an expired saved job")
  void restToggleAndList() throws Exception {
    JobPostingId job = publish(posting(newJob()).title("Accountant"));
    JobPostingId paused = publish(posting(newJob()).status("PAUSED"));
    String stub = seekerStub(seeker);

    MockHttpServletResponse added = call(post(toggleUrl(job)), stub);
    assertThat(added.getStatus()).as(added.getContentAsString()).isEqualTo(200);
    assertThat(body(added).path("saved").asBoolean()).isTrue();
    assertThat(body(call(post(toggleUrl(job)), stub)).path("saved").asBoolean()).isFalse();
    assertThat(body(call(post(toggleUrl(job)), stub)).path("saved").asBoolean()).isTrue();
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_job WHERE job_seeker_id = ?",
                seeker.value()))
        .isEqualTo(1);
    assertProblem(call(post(toggleUrl(paused)), stub), 409, "JOB_DISCOVERY_JOB_NOT_AVAILABLE");

    deliverAndWait(
        JOB_POSTING, envelope(new JobExpired(job, Instant.now())), "job-discovery.OnJobExpired");
    refreshIndices();
    MockHttpServletResponse list = call(get(API + "/interested-list"), stub);

    assertThat(list.getStatus()).isEqualTo(200);
    JsonNode items = body(list);
    assertThat(items).hasSize(1);
    assertThat(items.get(0).path("jobPostingId").asText()).isEqualTo(job.value().toString());
    assertThat(items.get(0).path("title").asText()).isEqualTo("Accountant");
    assertThat(items.get(0).path("expired").asBoolean()).isTrue();
    assertThat(items.get(0).path("available").asBoolean()).isFalse();
    assertThat(items.get(0).path("status").asText()).isEqualTo("EXPIRED");
    assertThat(items.get(0).has("savedAt")).isTrue();
  }
}
