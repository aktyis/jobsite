package org.jobsite.cvjobanalysis.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.integration.support.CvJobAnalysisIntegrationTest;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S6: tasks in {@code renormalization_task} and the worker against the real database. */
class ReNormalizationIT extends CvJobAnalysisIntegrationTest {

  @AfterEach
  void resetTaxonomyVersion() {
    taxonomy.version(4);
  }

  private void build(JobSeekerId seeker, long revision, String code) {
    seekerProfiles.put(confirmedProfile(seeker, revision, skillDto(code, "PRIMARY")));
    EventEnvelope<ProfileUpdated> env =
        envelopes.envelope(new ProfileUpdated(seeker, List.of("SKILLS")));
    deliver(JOB_SEEKER_PROFILE, env);
    awaitInbox(env, ON_PROFILE_UPDATED, "PROCESSED");
  }

  private List<Map<String, Object>> tasksOf(JobSeekerId seeker) {
    return jdbc.sql(
            "SELECT status, attempts, taxonomy_version, last_error FROM"
                + " cv_job_analysis.renormalization_task WHERE target_type = 'SEEKER' AND target_id = :t")
        .param("t", seeker.value())
        .query()
        .listOfRows();
  }

  private EventEnvelope<TaxonomyUpdated> release(long version, ChangeType type) {
    return envelopes.envelope(
        new TaxonomyUpdated(
            new TaxonomyVersion(version),
            List.of(new TaxonomyChange(TaxonomyItemType.SKILL, "S-ACCOUNTING", type))));
  }

  @Test
  @DisplayName(
      "T-BC09-I08 AC-BC09-19 #36 creates one PENDING task for the seeker that uses the retired skill and none for the other; the same release twice does not duplicate it; the worker rebuilds and marks it DONE")
  void taskLifecycle() {
    JobSeekerId affected = newSeeker();
    JobSeekerId other = newSeeker();
    build(affected, 7, "S-ACCOUNTING");
    build(other, 3, "S-SQL");
    taxonomy.version(5);
    EventEnvelope<TaxonomyUpdated> first = release(5, ChangeType.RETIRED);
    EventEnvelope<TaxonomyUpdated> second = release(5, ChangeType.RETIRED);

    deliver(TAXONOMY, first);
    awaitInbox(first, ON_TAXONOMY_UPDATED, "PROCESSED");
    deliver(TAXONOMY, second);
    awaitInbox(second, ON_TAXONOMY_UPDATED, "PROCESSED");

    List<Map<String, Object>> tasks = tasksOf(affected);
    assertThat(tasks).hasSize(1);
    assertThat(tasks.get(0).get("status")).isEqualTo("PENDING");
    assertThat(((Number) tasks.get(0).get("taxonomy_version")).longValue()).isEqualTo(5);
    assertThat(tasksOf(other)).isEmpty();

    worker.processNext();

    assertThat(tasksOf(affected).get(0).get("status")).isEqualTo("DONE");
    Map<String, Object> analysis =
        jdbc.sql(
                "SELECT profile_version, built_from_taxonomy_version FROM"
                    + " cv_job_analysis.seeker_analysis WHERE job_seeker_id = :s")
            .param("s", affected.value())
            .query()
            .singleRow();
    assertThat(((Number) analysis.get("profile_version")).intValue()).isEqualTo(2);
    assertThat(((Number) analysis.get("built_from_taxonomy_version")).longValue()).isEqualTo(5);
    assertThat(outboxCount("SeekerMatchingProfileUpdated", affected.value().toString()))
        .isEqualTo(2);
    assertThat(
            count(
                "SELECT profile_version FROM cv_job_analysis.seeker_analysis WHERE job_seeker_id = ?",
                other.value()))
        .isOne();
    assertThat(outboxCount("SeekerMatchingProfileUpdated", other.value().toString())).isOne();
  }

  @Test
  @DisplayName(
      "T-BC09-I08 a reference-only release creates no task; an ADDED code creates none either")
  void nothingToDo() {
    JobSeekerId seeker = newSeeker();
    build(seeker, 7, "S-ACCOUNTING");
    taxonomy.version(6);
    EventEnvelope<TaxonomyUpdated> added = release(6, ChangeType.ADDED);
    EventEnvelope<TaxonomyUpdated> reference =
        envelopes.envelope(
            new TaxonomyUpdated(
                new TaxonomyVersion(6),
                List.of(
                    new TaxonomyChange(
                        TaxonomyItemType.REFERENCE_ITEM,
                        "GOVERNORATE:HEBRON",
                        ChangeType.RENAMED))));

    deliver(TAXONOMY, added);
    awaitInbox(added, ON_TAXONOMY_UPDATED, "PROCESSED");
    deliver(TAXONOMY, reference);
    awaitInbox(reference, ON_TAXONOMY_UPDATED, "PROCESSED");

    assertThat(tasksOf(seeker)).isEmpty();
  }
}
