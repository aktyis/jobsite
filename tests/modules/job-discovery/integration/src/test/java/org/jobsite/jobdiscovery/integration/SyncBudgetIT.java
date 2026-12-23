package org.jobsite.jobdiscovery.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.concurrent.CountDownLatch;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.integration.support.JobDiscoveryIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;

/**
 * T-BC12-A03 and T-BC12-A06 / AC-BC12-37: the synchronous-call budgets live in the adapters
 * (properties {@code jobsite.job-discovery.matching.timeout} and {@code
 * jobsite.job-discovery.query-understanding.timeout}, set to {@code PT0.2S} here). The upstream
 * fakes block on a latch, so the adapter's timeout (not the test) ends the wait; the tests never
 * measure wall-clock time and always release the latch.
 */
@TestPropertySource(
    properties = {
      "jobsite.job-discovery.matching.timeout=PT0.2S",
      "jobsite.job-discovery.query-understanding.timeout=PT0.2S"
    })
class SyncBudgetIT extends JobDiscoveryIntegrationTest {

  private static final String LISTINGS = API + "/job-listings";

  @Test
  @DisplayName(
      "T-BC12-A03 / AC-BC12-37: BC-11 not answering inside the budget gives 200 with matchDegraded=true and no"
          + " match percentages; with a prompt BC-11 the flag is false and percentages are present")
  void matchingBudget() throws Exception {
    JobPostingId job = publish(posting(newJob()).title("Accountant"));
    JobSeekerId seeker = newSeeker();
    matching.score(job, 83);

    MockHttpServletResponse prompt =
        call(get(LISTINGS).param("keywords", "accountant"), seekerStub(seeker));
    assertThat(prompt.getStatus()).isEqualTo(200);
    assertThat(body(prompt).path("matchDegraded").asBoolean()).isFalse();
    assertThat(body(prompt).path("items").get(0).path("matchPercentage").asInt()).isEqualTo(83);

    CountDownLatch release = new CountDownLatch(1);
    matching.blockOn(release);
    try {
      MockHttpServletResponse slow =
          call(get(LISTINGS).param("keywords", "accountant"), seekerStub(seeker));

      assertThat(slow.getStatus()).as(slow.getContentAsString()).isEqualTo(200);
      JsonNode json = body(slow);
      assertThat(json.path("matchDegraded").asBoolean()).isTrue();
      assertThat(json.path("items")).hasSize(1);
      assertThat(json.path("items").get(0).hasNonNull("matchPercentage")).isFalse();
    } finally {
      release.countDown();
    }
  }

  @Test
  @DisplayName(
      "T-BC12-A06 / AC-BC12-37: BC-09 not answering inside the budget gives 200 with expansionDegraded=true and the"
          + " literal keyword search; a prompt BC-09 expands synonyms")
  void expansionBudget() throws Exception {
    publish(posting(newJob()).title("Accountant"));
    understanding.synonym("bookkeeper", "accountant");

    MockHttpServletResponse prompt = call(get(LISTINGS).param("keywords", "bookkeeper"), null);
    assertThat(prompt.getStatus()).isEqualTo(200);
    assertThat(body(prompt).path("expansionDegraded").asBoolean()).isFalse();
    assertThat(body(prompt).path("items")).hasSize(1);

    CountDownLatch release = new CountDownLatch(1);
    understanding.blockOn(release);
    try {
      MockHttpServletResponse slow = call(get(LISTINGS).param("keywords", "bookkeeper"), null);

      assertThat(slow.getStatus()).as(slow.getContentAsString()).isEqualTo(200);
      assertThat(body(slow).path("expansionDegraded").asBoolean()).isTrue();
      assertThat(body(slow).path("items")).isEmpty();
    } finally {
      release.countDown();
    }
  }
}
