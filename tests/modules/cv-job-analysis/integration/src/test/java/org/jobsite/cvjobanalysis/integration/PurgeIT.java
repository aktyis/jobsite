package org.jobsite.cvjobanalysis.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.integration.support.ScriptedLanguageModel.token;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.integration.support.CvJobAnalysisIntegrationTest;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S7 (SAGA-AD-5): the #8 purge, its single transaction and the purge guard. */
class PurgeIT extends CvJobAnalysisIntegrationTest {

  @AfterEach
  void resetTaxonomyVersion() {
    taxonomy.version(4);
  }

  private static final String CV =
      token(FieldSection.PERSONAL, 90, "Layla Haddad")
          + " "
          + token(FieldSection.SKILL, 85, "Excel");

  private EventEnvelope<AccountDeletionRequested> deletion(JobSeekerId seeker) {
    return envelopes.envelope(new AccountDeletionRequested(seeker, java.time.Instant.now()));
  }

  /** CV parsed, profile built, one pending SEEKER task. */
  private UUID givenSeekerData(JobSeekerId seeker) {
    Upload u = uploadCv(seeker, CV);
    seekerProfiles.put(confirmedProfile(seeker, 7, skillDto("S-ACCOUNTING", "PRIMARY")));
    EventEnvelope<ProfileUpdated> p =
        envelopes.envelope(new ProfileUpdated(seeker, List.of("SKILLS")));
    deliver(JOB_SEEKER_PROFILE, p);
    awaitInbox(p, ON_PROFILE_UPDATED, "PROCESSED");
    taxonomy.version(5);
    EventEnvelope<TaxonomyUpdated> t =
        envelopes.envelope(
            new TaxonomyUpdated(
                new TaxonomyVersion(5),
                List.of(
                    new TaxonomyChange(
                        TaxonomyItemType.SKILL, "S-ACCOUNTING", ChangeType.RETIRED))));
    deliver(TAXONOMY, t);
    awaitInbox(t, ON_TAXONOMY_UPDATED, "PROCESSED");
    assertThat(rows(seeker)).as("seed data present").isEqualTo(6);
    return u.resumeId();
  }

  /**
   * parsed_resume + extracted_field + seeker_analysis + seeker_analysis_code + seeker task rows.
   */
  private long rows(JobSeekerId seeker) {
    UUID s = seeker.value();
    return count("SELECT count(*) FROM cv_job_analysis.parsed_resume WHERE job_seeker_id = ?", s)
        + count(
            "SELECT count(*) FROM cv_job_analysis.extracted_field f JOIN cv_job_analysis.parsed_resume p"
                + " ON p.id = f.parsed_resume_id WHERE p.job_seeker_id = ?",
            s)
        + count("SELECT count(*) FROM cv_job_analysis.seeker_analysis WHERE job_seeker_id = ?", s)
        + count(
            "SELECT count(*) FROM cv_job_analysis.seeker_analysis_code WHERE job_seeker_id = ?", s)
        + count(
            "SELECT count(*) FROM cv_job_analysis.renormalization_task WHERE target_type = 'SEEKER'"
                + " AND target_id = ?",
            s);
  }

  @Test
  @DisplayName(
      "T-BC09-I09 AC-BC09-20 INV-BC09-18 #8 removes the parsed CV, fields, profile, code index and pending task of the seeker, writes the tombstone and one SeekerDataPurged(CVA) outbox row; another seeker keeps its rows")
  void purgeDeletesAndAcknowledges() throws Exception {
    JobSeekerId seeker = newSeeker();
    JobSeekerId bystander = newSeeker();
    givenSeekerData(seeker);
    givenSeekerData(bystander);
    long bystanderRows = rows(bystander);
    EventEnvelope<AccountDeletionRequested> env = deletion(seeker);

    deliver(JOB_SEEKER_PROFILE, env);
    awaitInbox(env, ON_ACCOUNT_DELETION, "PROCESSED");

    assertThat(rows(seeker)).isZero();
    assertThat(rows(bystander)).isEqualTo(bystanderRows);
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.purged_seeker WHERE job_seeker_id = ? AND purged_at IS NOT NULL",
                seeker.value()))
        .isOne();
    assertThat(outboxCount("SeekerDataPurged", seeker.value().toString())).isOne();
    JsonNode payload = outboxPayload("SeekerDataPurged", seeker.value().toString());
    assertThat(payload.get("context").asText()).isEqualTo("CVA");
    assertThat(payload.get("jobSeekerId").asText()).isEqualTo(seeker.value().toString());
    assertThat(payload.get("purgedAt")).isNotNull();
    assertThat(outboxCount("SeekerDataPurged", bystander.value().toString())).isZero();
  }

  @Test
  @DisplayName(
      "T-BC09-I09 INV-BC09-18 deletion and acknowledgement are one transaction: when the outbox insert of #46 fails every row stays and there is no tombstone")
  void purgeIsAtomic() {
    JobSeekerId seeker = newSeeker();
    givenSeekerData(seeker);
    long before = rows(seeker);
    Runnable drop = failOutboxInsert("SeekerDataPurged", seeker.value().toString());
    try {
      EventEnvelope<AccountDeletionRequested> env = deletion(seeker);
      deliver(JOB_SEEKER_PROFILE, env);
      awaitAttempted(env, ON_ACCOUNT_DELETION);

      assertThat(inboxStatus(env, ON_ACCOUNT_DELETION)).isNotEqualTo("PROCESSED");
      assertThat(rows(seeker)).isEqualTo(before);
      assertThat(
              count(
                  "SELECT count(*) FROM cv_job_analysis.purged_seeker WHERE job_seeker_id = ?",
                  seeker.value()))
          .isZero();
      assertThat(outboxCount("SeekerDataPurged", seeker.value().toString())).isZero();
    } finally {
      drop.run();
    }
  }

  @Test
  @DisplayName(
      "T-BC09-I14 AC-BC09-28 INV-BC09-27 after the purge a late #3 and #4 are PROCESSED without creating rows or #10 / #12; a repeated #8 is acknowledged again; the earlier ResumeParsed payload had taxonomyVersion as a JSON number (CX-03)")
  void purgeGuard() throws Exception {
    JobSeekerId seeker = newSeeker();
    givenSeekerData(seeker);
    assertThat(
            outboxPayload("ResumeParsed", seeker.value().toString())
                .get("taxonomyVersion")
                .isNumber())
        .isTrue();
    EventEnvelope<AccountDeletionRequested> env = deletion(seeker);
    deliver(JOB_SEEKER_PROFILE, env);
    awaitInbox(env, ON_ACCOUNT_DELETION, "PROCESSED");
    long parsedEvents = outboxCount("ResumeParsed", seeker.value().toString());
    long profileEvents = outboxCount("SeekerMatchingProfileUpdated", seeker.value().toString());

    Upload late = deliverCv(seeker, CV);
    awaitInbox(late.envelope(), ON_RESUME_UPLOADED, "PROCESSED");
    EventEnvelope<ProfileUpdated> p =
        envelopes.envelope(new ProfileUpdated(seeker, List.of("SKILLS")));
    deliver(JOB_SEEKER_PROFILE, p);
    awaitInbox(p, ON_PROFILE_UPDATED, "PROCESSED");
    EventEnvelope<AccountDeletionRequested> again = deletion(seeker);
    deliver(JOB_SEEKER_PROFILE, again);
    awaitInbox(again, ON_ACCOUNT_DELETION, "PROCESSED");

    assertThat(rows(seeker)).isZero();
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.parsed_resume WHERE resume_id = ?",
                late.resumeId()))
        .isZero();
    assertThat(outboxCount("ResumeParsed", seeker.value().toString())).isEqualTo(parsedEvents);
    assertThat(outboxCount("ResumeParsingFailed", seeker.value().toString())).isZero();
    assertThat(outboxCount("SeekerMatchingProfileUpdated", seeker.value().toString()))
        .isEqualTo(profileEvents);
    assertThat(outboxCount("SeekerDataPurged", seeker.value().toString())).isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.purged_seeker WHERE job_seeker_id = ?",
                seeker.value()))
        .isOne();
  }
}
