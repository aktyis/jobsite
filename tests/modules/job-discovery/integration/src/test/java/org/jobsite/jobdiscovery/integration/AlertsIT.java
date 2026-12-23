package org.jobsite.jobdiscovery.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.jobdiscovery.application.command.ResumeAlertsForSeeker;
import org.jobsite.jobdiscovery.application.command.SaveSearch;
import org.jobsite.jobdiscovery.application.command.SuspendAlertsForSeeker;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.integration.support.JobDiscoveryIntegrationTest;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** T-BC12-I04, T-BC12-I06 and the alert path on the real percolator (slice S7). */
class AlertsIT extends JobDiscoveryIntegrationTest {

  @Autowired SavedSearchQueryIndex savedSearchIndex;
  @Autowired JobListingIndex listingIndex;

  private final JobSeekerId seeker = newSeeker();

  private SearchCriteria rbhFullTime() {
    return new SearchCriteria(
        null,
        Set.of(new Location("PS-RBH", null)),
        null,
        Set.of(ContractType.FULL_TIME),
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  private SavedSearchId save(String name, SearchCriteria criteria) {
    SavedSearchId id =
        assertSuccess(
            commands.send(new SaveSearch(seeker, name, criteria, true, AlertDelivery.IMMEDIATE)));
    await(Duration.ofSeconds(20))
        .untilAsserted(() ->
            assertThat(
                    osDocument("saved_search_queries", id.value().toString())
                        .path("savedSearchId")
                        .asText())
                .isEqualTo(id.value().toString()));
    return id;
  }

  private EventEnvelope<JobPublished> publishedEvent(JobPostingId job) {
    var view = postings.findById(job).orElseThrow();
    return envelope(
        new JobPublished(
            job,
            view.employerId(),
            PostingSourceType.EMPLOYER,
            view.publishedAt(),
            view.deadline()));
  }

  @Test
  @DisplayName(
      "T-BC12-I06 / AC-BC12-28 / AC-BC12-38: the real percolator pre-filters; a matching job produces one"
          + " SavedSearchMatched with the delivery, a non-matching job none, and a suspended saved search"
          + " is not percolated")
  void percolatorMatchesOnlyWhenNotSuspended() throws Exception {
    SavedSearchId id = save("RBH FT", rbhFullTime());

    JobPostingId match = publish(posting(newJob()).governorate("PS-RBH").contractType("FULL_TIME"));
    publish(posting(newJob()).governorate("PS-NBS").contractType("FULL_TIME"));
    publish(posting(newJob()).governorate("PS-RBH").contractType("PART_TIME"));

    assertThat(outboxCount("SavedSearchMatched", seeker.toString())).isEqualTo(1);
    JsonNode payload = latestOutboxPayload("SavedSearchMatched", seeker.toString());
    assertThat(payload.path("savedSearchId").asText()).isEqualTo(id.value().toString());
    assertThat(payload.path("jobPostingId").asText()).isEqualTo(match.value().toString());
    assertThat(payload.path("delivery").asText()).isEqualTo("IMMEDIATE");
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search_match WHERE saved_search_id = ?",
                id.value()))
        .isEqualTo(1);

    assertSuccess(commands.send(new SuspendAlertsForSeeker(seeker, clock.instant())));
    await(Duration.ofSeconds(20))
        .untilAsserted(() ->
            assertThat(
                    osDocument("saved_search_queries", id.value().toString())
                        .path("alertsSuspended")
                        .asBoolean())
                .isTrue());

    JobPostingId whileSuspended =
        publish(posting(newJob()).governorate("PS-RBH").contractType("FULL_TIME"));

    assertThat(outboxCount("SavedSearchMatched", seeker.toString())).isEqualTo(1);
    refreshIndices();
    var listing = listingIndex.findById(whileSuspended).orElseThrow();
    assertThat(savedSearchIndex.percolate(listing)).isEmpty();

    assertSuccess(
        commands.send(new ResumeAlertsForSeeker(seeker, clock.instant().plusSeconds(60))));
    await(Duration.ofSeconds(20))
        .untilAsserted(() -> assertThat(savedSearchIndex.percolate(listing)).containsExactly(id));
  }

  @Test
  @DisplayName(
      "T-BC12-I06 / BC12-Q08: keywords are matched literally on title and summary by the percolator")
  void keywordsAreMatchedLiterally() throws Exception {
    save(
        "Accountants",
        new SearchCriteria(
            "accountant", null, null, null, null, null, null, null, null, null, null));

    publish(posting(newJob()).title("Chef"));
    JobPostingId hit = publish(posting(newJob()).title("Senior Accountant"));

    assertThat(outboxCount("SavedSearchMatched", seeker.toString())).isEqualTo(1);
    assertThat(
            latestOutboxPayload("SavedSearchMatched", seeker.toString())
                .path("jobPostingId")
                .asText())
        .isEqualTo(hit.value().toString());
    assertThat(understanding.asked()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC12-I04 / T-BC12-A15: the same #22 eventId twice leaves one inbox row, one listing and one"
          + " SavedSearchMatched; a new eventId for the same job (resume) emits no second alert")
  void redeliveryAndResumeAreIdempotent() throws Exception {
    save("RBH FT", rbhFullTime());
    JobPostingId job = newJob();
    postings.put(posting(job).governorate("PS-RBH").contractType("FULL_TIME").build());
    EventEnvelope<JobPublished> first = publishedEvent(job);

    deliverAndWait(JOB_POSTING, first, ON_JOB_PUBLISHED);
    deliver(JOB_POSTING, first);
    awaitQuiet();
    refreshIndices();

    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.inbox WHERE event_id = ? AND handler_name = ?",
                first.eventId(),
                ON_JOB_PUBLISHED))
        .isEqualTo(1);
    assertThat(osCount("job_listings", "{\"term\":{\"_id\":\"" + job.value() + "\"}}"))
        .isEqualTo(1);
    assertThat(outboxCount("SavedSearchMatched", seeker.toString())).isEqualTo(1);

    deliverAndWait(JOB_POSTING, publishedEvent(job), ON_JOB_PUBLISHED);

    assertThat(outboxCount("SavedSearchMatched", seeker.toString())).isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search_match WHERE job_posting_id = ?",
                job.value()))
        .isEqualTo(1);
  }
}
