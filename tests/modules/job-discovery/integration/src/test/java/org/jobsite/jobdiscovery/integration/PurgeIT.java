package org.jobsite.jobdiscovery.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.jobdiscovery.application.command.SaveSearch;
import org.jobsite.jobdiscovery.application.command.ToggleSavedJob;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.integration.support.JobDiscoveryIntegrationTest;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T-BC12-I12, T-BC12-A19 (inbox part) and the saga step JD of AccountDeletion (INV-BC12-12). */
class PurgeIT extends JobDiscoveryIntegrationTest {

  private final JobSeekerId seeker = newSeeker();
  private final JobSeekerId bystander = newSeeker();

  private SearchCriteria rbh() {
    return new SearchCriteria(
        null,
        Set.of(new Location("PS-RBH", null)),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  private SavedSearchId seed(JobSeekerId who, JobPostingId job) throws Exception {
    assertSuccess(commands.send(new ToggleSavedJob(who, job)));
    SavedSearchId id =
        assertSuccess(
            commands.send(new SaveSearch(who, "RBH", rbh(), true, AlertDelivery.IMMEDIATE)));
    await(Duration.ofSeconds(20))
        .untilAsserted(() ->
            assertThat(osDocument("saved_search_queries", id.value().toString()).has("query"))
                .isTrue());
    return id;
  }

  private EventEnvelope<AccountDeletionRequested> deletion(JobSeekerId who) {
    return envelope(new AccountDeletionRequested(who, clock.instant()));
  }

  private long purgedAcks(JobSeekerId who) {
    return outboxCount("SeekerDataPurged", who.toString());
  }

  private long rows(String table, String column, JobSeekerId who) {
    return count(
        "SELECT count(*) FROM job_discovery." + table + " WHERE " + column + " = ?", who.value());
  }

  @Test
  @DisplayName(
      "T-BC12-I12 / AC-BC12-32: #8 deletes the interested list, saved searches, matches, alert state and percolator"
          + " documents of the seeker, writes the tombstone and one #46(JD) acknowledgement, in one transaction;"
          + " the bystander is untouched")
  void accountDeletionPurgesEverything() throws Exception {
    JobPostingId job = publish(posting(newJob()));
    SavedSearchId mine = seed(seeker, job);
    SavedSearchId theirs = seed(bystander, job);
    publish(posting(newJob()).governorate("PS-RBH"));
    for (JobSeekerId who : java.util.List.of(seeker, bystander)) {
      deliverAndWait(
          JOB_SEEKER_PROFILE,
          envelope(new JobSeekerDeactivated(who, "test", false)),
          ON_DEACTIVATED);
      assertThat(rows("saved_job", "job_seeker_id", who)).isEqualTo(1);
      assertThat(rows("saved_search", "owner_id", who)).isEqualTo(1);
      assertThat(rows("saved_search_match", "job_seeker_id", who)).isEqualTo(1);
      assertThat(rows("seeker_alert_state", "job_seeker_id", who)).isEqualTo(1);
    }

    deliverAndWait(JOB_SEEKER_PROFILE, deletion(seeker), ON_DELETION);

    assertThat(rows("saved_job", "job_seeker_id", seeker)).isZero();
    assertThat(rows("interested_list", "job_seeker_id", seeker)).isZero();
    assertThat(rows("saved_search", "owner_id", seeker)).isZero();
    assertThat(rows("saved_search_match", "job_seeker_id", seeker)).isZero();
    assertThat(rows("seeker_alert_state", "job_seeker_id", seeker)).isZero();
    assertThat(rows("purged_seeker", "job_seeker_id", seeker)).isEqualTo(1);
    assertThat(osDocument("saved_search_queries", mine.value().toString()).isMissingNode())
        .isTrue();
    assertThat(purgedAcks(seeker)).isEqualTo(1);
    JsonNode ack = latestOutboxPayload("SeekerDataPurged", seeker.toString());
    assertThat(ack.path("context").asText()).isEqualTo("JD");
    assertThat(ack.path("jobSeekerId").asText()).isEqualTo(seeker.value().toString());

    assertThat(rows("saved_job", "job_seeker_id", bystander)).isEqualTo(1);
    assertThat(rows("saved_search", "owner_id", bystander)).isEqualTo(1);
    assertThat(rows("saved_search_match", "job_seeker_id", bystander)).isEqualTo(1);
    assertThat(rows("seeker_alert_state", "job_seeker_id", bystander)).isEqualTo(1);
    assertThat(osDocument("saved_search_queries", theirs.value().toString()).has("query")).isTrue();
    assertThat(purgedAcks(bystander)).isZero();
  }

  @Test
  @DisplayName(
      "T-BC12-A19: the same #8 eventId delivered twice is processed once (one inbox row, one #46); a new"
          + " eventId for the same seeker acknowledges again (INV-BC12-12 idempotent)")
  void redeliveryAcknowledgesOnlyOncePerEvent() throws Exception {
    EventEnvelope<AccountDeletionRequested> first = deletion(seeker);

    deliverAndWait(JOB_SEEKER_PROFILE, first, ON_DELETION);
    deliver(JOB_SEEKER_PROFILE, first);
    awaitQuiet();

    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.inbox WHERE event_id = ? AND handler_name = ?",
                first.eventId(),
                ON_DELETION))
        .isEqualTo(1);
    assertThat(purgedAcks(seeker)).isEqualTo(1);

    deliverAndWait(JOB_SEEKER_PROFILE, deletion(seeker), ON_DELETION);

    assertThat(purgedAcks(seeker)).isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.purged_seeker WHERE job_seeker_id = ?",
                seeker.value()))
        .isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC12-I12: if the #46(JD) outbox insert fails the whole purge rolls back (rows and tombstone"
          + " stay); after the failure is lifted the retry completes it")
  void purgeIsAtomic() throws Exception {
    JobPostingId job = publish(posting(newJob()));
    seed(seeker, job);
    EventEnvelope<AccountDeletionRequested> event = deletion(seeker);
    Runnable undo = failOutboxInsert("SeekerDataPurged", seeker.toString());

    deliver(JOB_SEEKER_PROFILE, event);
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> assertThat(inboxRow(event, ON_DELETION)).isNotNull());
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> assertThat(inboxStatus(event, ON_DELETION)).isEqualTo("FAILED"));

    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_job WHERE job_seeker_id = ?",
                seeker.value()))
        .isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search WHERE owner_id = ?",
                seeker.value()))
        .isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.purged_seeker WHERE job_seeker_id = ?",
                seeker.value()))
        .isZero();
    assertThat(purgedAcks(seeker)).isZero();

    undo.run();
    clock.advance(Duration.ofHours(1));
    await(Duration.ofSeconds(30)).until(() -> "PROCESSED".equals(inboxStatus(event, ON_DELETION)));

    assertThat(purgedAcks(seeker)).isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_job WHERE job_seeker_id = ?",
                seeker.value()))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.purged_seeker WHERE job_seeker_id = ?",
                seeker.value()))
        .isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC12-I12 / AC-BC12-40 / T-SAGA-AccountDeletion-22: after the purge the seeker's own writers answer 404"
          + " JOB_DISCOVERY_NOT_FOUND and nothing is re-created")
  void tombstoneStopsLaterWriters() throws Exception {
    deliverAndWait(JOB_SEEKER_PROFILE, deletion(seeker), ON_DELETION);

    var created =
        call(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                    API + "/saved-searches")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(
                    "{\"name\":\"Late\",\"criteria\":{\"governorates\":[\"PS-RBH\"]},\"alertEnabled\":true,\"alertDelivery\":\"IMMEDIATE\"}"),
            seekerStub(seeker));

    assertProblem(created, 404, "JOB_DISCOVERY_NOT_FOUND");
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search WHERE owner_id = ?",
                seeker.value()))
        .isZero();
    JobPostingId job = publish(posting(newJob()));
    assertProblem(
        call(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                API + "/interested-list/jobs/" + job.value() + "/toggle"),
            seekerStub(seeker)),
        404,
        "JOB_DISCOVERY_NOT_FOUND");
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_job WHERE job_seeker_id = ?",
                seeker.value()))
        .isZero();
  }
}
