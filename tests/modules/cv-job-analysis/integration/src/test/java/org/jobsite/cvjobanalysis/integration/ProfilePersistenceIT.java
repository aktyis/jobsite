package org.jobsite.cvjobanalysis.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.integration.support.ScriptedLanguageModel.token;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.backoffice.contracts.events.SystemSettingChanged;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;
import org.jobsite.cvjobanalysis.contracts.api.WeightedSkillView;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.JobAnalysis;
import org.jobsite.cvjobanalysis.domain.model.SeekerAnalysis;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyItemType;
import org.jobsite.cvjobanalysis.integration.support.CvJobAnalysisIntegrationTest;
import org.jobsite.cvjobanalysis.integration.support.FakeUpstreamJobPostingReader;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slices S2, S4, S5: aggregates with jsonb profiles, code indexes, settings (I03, I08, A27). */
class ProfilePersistenceIT extends CvJobAnalysisIntegrationTest {

  /**
   * Restores 70 through the module itself (a #39 with a later occurredAt), so that a policy the
   * module holds in memory is reset too, and only then rewinds the row's {@code changed_at}.
   */
  @AfterEach
  void resetSetting() {
    EnvelopeFactory later =
        new EnvelopeFactory(
            Clock.fixed(Instant.now().plus(Duration.ofHours(3)), java.time.ZoneOffset.UTC),
            new org.jobsite.buildingblocks.testing.SequentialIdGenerator(0x70000));
    var reset =
        later.envelope(
            new SystemSettingChanged(THRESHOLD_KEY, "70", new AdminId(UUID.randomUUID())));
    deliver(BACK_OFFICE, reset);
    awaitInbox(reset, ON_SETTING_CHANGED, "PROCESSED");
    jdbc.sql(
            "UPDATE cv_job_analysis.analysis_setting SET setting_value = '70', changed_at ="
                + " timestamptz '2000-01-01 00:00:00+00' WHERE setting_key = :k")
        .param("k", THRESHOLD_KEY)
        .update();
  }

  private void buildSeekerProfile(JobSeekerId seeker, long revision, String... skillCodes) {
    var skills = new ArrayList<org.jobsite.jobseekerprofile.contracts.api.SkillDto>();
    for (String code : skillCodes) {
      skills.add(skillDto(code, "PRIMARY"));
    }
    seekerProfiles.put(
        confirmedProfile(
            seeker,
            revision,
            skills.toArray(new org.jobsite.jobseekerprofile.contracts.api.SkillDto[0])));
    EventEnvelope<ProfileUpdated> env =
        envelopes.envelope(new ProfileUpdated(seeker, List.of("SKILLS")));
    deliver(JOB_SEEKER_PROFILE, env);
    awaitInbox(env, ON_PROFILE_UPDATED, "PROCESSED");
  }

  private List<String> seekerCodes(JobSeekerId seeker) {
    return jdbc.sql(
            "SELECT item_type || ':' || code FROM cv_job_analysis.seeker_analysis_code WHERE"
                + " job_seeker_id = :s")
        .param("s", seeker.value())
        .query(String.class)
        .list();
  }

  @Test
  @DisplayName(
      "T-BC09-I03 AC-BC09-09 AC-BC09-10 a SeekerAnalysis is stored as a versioned jsonb profile with its excluded items and code index rows; a rebuild rewrites the index and bumps the version; the reader facade shows it")
  void seekerAnalysisRoundTrip() throws Exception {
    JobSeekerId seeker = newSeeker();

    buildSeekerProfile(seeker, 7, "S-EXCEL", "S-OLD", "S-UNKNOWN");

    Map<String, Object> row =
        jdbc.sql(
                "SELECT profile_version, built_from_taxonomy_version, built_from_profile_revision,"
                    + " profile->>'schema' AS schema, excluded_items::text AS excluded"
                    + " FROM cv_job_analysis.seeker_analysis WHERE job_seeker_id = :s")
            .param("s", seeker.value())
            .query()
            .singleRow();
    assertThat(((Number) row.get("profile_version")).intValue()).isEqualTo(1);
    assertThat(((Number) row.get("built_from_taxonomy_version")).longValue())
        .isEqualTo(taxonomy.currentVersion().value());
    assertThat(((Number) row.get("built_from_profile_revision")).longValue()).isEqualTo(7);
    assertThat(row.get("schema")).isEqualTo("1");
    assertThat((String) row.get("excluded")).contains("S-UNKNOWN").contains("UNKNOWN_CODE");
    assertThat(seekerCodes(seeker)).containsExactlyInAnyOrder("SKILL:S-EXCEL", "SKILL:S-OLD");
    assertThat(outboxCount("SeekerMatchingProfileUpdated", seeker.value().toString())).isOne();
    JsonNode payload = outboxPayload("SeekerMatchingProfileUpdated", seeker.value().toString());
    List<String> keys = new ArrayList<>();
    payload.fieldNames().forEachRemaining(keys::add);
    assertThat(keys).containsExactlyInAnyOrder("jobSeekerId", "profileVersion");
    assertThat(payload.get("profileVersion").asInt()).isEqualTo(1);

    SeekerMatchingProfileView v = matchingProfiles.findSeekerMatchingProfile(seeker).orElseThrow();
    assertThat(v.profileVersion()).isEqualTo(1);
    assertThat(v.skills())
        .containsExactlyInAnyOrder(
            new WeightedSkillView("S-EXCEL", "PRIMARY", "HARD"),
            new WeightedSkillView("S-OLD", "PRIMARY", "HARD"));
    assertThat(v.totalExperienceYears()).isNull();
    assertThat(v.languages()).isEmpty();
    assertThat(v.salaryExpectation()).isNull();

    buildSeekerProfile(seeker, 8, "S-SQL");

    assertThat(seekerCodes(seeker))
        .as("code index rewritten on save")
        .containsExactly("SKILL:S-SQL");
    SeekerAnalysis loaded = seekerAnalysisRepository.findById(seeker).orElseThrow();
    assertThat(loaded.profileVersion()).isEqualTo(2);
    assertThat(loaded.usedCodes())
        .containsExactly(new TaxonomyCodeRef(TaxonomyItemType.SKILL, "S-SQL"));
    assertThat(outboxCount("SeekerMatchingProfileUpdated", seeker.value().toString())).isEqualTo(2);
    assertThat(matchingProfiles.findSeekerMatchingProfile(seeker).orElseThrow().profileVersion())
        .isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC09-A27 AC-BC09-12 the MatchingProfileReader facade answers Optional.empty for an unknown seeker and an unknown posting")
  void unknownProfilesAreEmpty() {
    assertThat(matchingProfiles.findSeekerMatchingProfile(newSeeker())).isEmpty();
    assertThat(matchingProfiles.findJobRequirementProfile(new JobPostingId(UUID.randomUUID())))
        .isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-I03 AC-BC09-16 AC-BC09-25 a JobAnalysis of a partner posting is stored with its fingerprint, inferred fields, inferred skills and code index; an unchanged posting is skipped")
  void jobAnalysisRoundTrip() throws Exception {
    JobPostingId job = new JobPostingId(UUID.randomUUID());
    jobPostings.put(
        FakeUpstreamJobPostingReader.view(
            job,
            null,
            "Accountant",
            "Accountant, 3-5 years experience. " + token(FieldSection.SKILL, 90, "Excel"),
            null,
            List.of(new RequiredSkillView("S-SQL", "REQUIRED")),
            null,
            null,
            "HEBRON"));
    EventEnvelope<JobPublished> env =
        envelopes.envelope(
            new JobPublished(job, null, PostingSourceType.PARTNER, Instant.now(), null));
    deliver(JOB_POSTING, env);
    awaitInbox(env, ON_JOB_PUBLISHED, "PROCESSED");

    Map<String, Object> row =
        jdbc.sql(
                "SELECT profile_version, employer_id, source_fingerprint, profile->>'schema' AS schema,"
                    + " inferred_fields::text AS inferred_fields, inferred_skill_codes::text AS inferred_skills"
                    + " FROM cv_job_analysis.job_analysis WHERE job_posting_id = :j")
            .param("j", job.value())
            .query()
            .singleRow();
    assertThat(((Number) row.get("profile_version")).intValue()).isEqualTo(1);
    assertThat(row.get("employer_id")).isNull();
    assertThat(String.valueOf(row.get("source_fingerprint")).trim()).matches("[0-9a-f]{64}");
    assertThat(row.get("schema")).isEqualTo("1");
    assertThat((String) row.get("inferred_fields"))
        .contains("OCCUPATION")
        .contains("EXPERIENCE_RANGE");
    assertThat((String) row.get("inferred_skills")).contains("S-EXCEL").doesNotContain("S-SQL");
    List<String> codes =
        jdbc.sql(
                "SELECT item_type || ':' || code FROM cv_job_analysis.job_analysis_code WHERE"
                    + " job_posting_id = :j")
            .param("j", job.value())
            .query(String.class)
            .list();
    assertThat(codes)
        .containsExactlyInAnyOrder("SKILL:S-SQL", "SKILL:S-EXCEL", "OCCUPATION:OCC-ACCOUNTANT");

    JobRequirementProfileView v = matchingProfiles.findJobRequirementProfile(job).orElseThrow();
    assertThat(v.employerId()).isNull();
    assertThat(v.occupationCode()).isEqualTo("OCC-ACCOUNTANT");
    assertThat(v.experienceRange().minYears()).isEqualTo(3);
    assertThat(v.experienceRange().maxYears()).isEqualTo(5);
    assertThat(v.inferredFields()).containsExactlyInAnyOrder("OCCUPATION", "EXPERIENCE_RANGE");
    assertThat(v.requiredSkills())
        .containsExactlyInAnyOrder(
            new WeightedSkillView("S-SQL", "REQUIRED", "HARD"),
            new WeightedSkillView("S-EXCEL", "PREFERRED", "HARD"));
    assertThat(v.trainingProgramCodes()).isEmpty();
    JobAnalysis loaded = jobAnalysisRepository.findById(job).orElseThrow();
    assertThat(loaded.profileVersion()).isEqualTo(1);
    assertThat(outboxCount("JobRequirementProfileUpdated", job.value().toString())).isOne();
    List<String> jobKeys = new ArrayList<>();
    outboxPayload("JobRequirementProfileUpdated", job.value().toString())
        .fieldNames()
        .forEachRemaining(jobKeys::add);
    assertThat(jobKeys)
        .as("ids and version only (P3-OUTBOX-PII)")
        .containsExactlyInAnyOrder("jobPostingId", "profileVersion");

    EventEnvelope<JobPublished> again =
        envelopes.envelope(
            new JobPublished(job, null, PostingSourceType.PARTNER, Instant.now(), null));
    deliver(JOB_POSTING, again);
    awaitInbox(again, ON_JOB_PUBLISHED, "PROCESSED");

    assertThat(jobAnalysisRepository.findById(job).orElseThrow().profileVersion()).isEqualTo(1);
    assertThat(outboxCount("JobRequirementProfileUpdated", job.value().toString())).isOne();
  }

  @Test
  @DisplayName(
      "T-BC09-I08 findUsingAnyCode on the code index returns exactly the analyses that use the code")
  void findUsingAnyCode() {
    JobSeekerId a = newSeeker();
    JobSeekerId b = newSeeker();
    JobSeekerId c = newSeeker();
    buildSeekerProfile(a, 1, "S-EXCEL");
    buildSeekerProfile(b, 1, "S-EXCEL", "S-SQL");
    buildSeekerProfile(c, 1, "S-SQL");

    List<JobSeekerId> excel =
        seekerAnalysisRepository.findUsingAnyCode(
            Set.of(new TaxonomyCodeRef(TaxonomyItemType.SKILL, "S-EXCEL")));
    List<JobSeekerId> none =
        seekerAnalysisRepository.findUsingAnyCode(
            Set.of(new TaxonomyCodeRef(TaxonomyItemType.OCCUPATION, "S-EXCEL")));

    assertThat(excel).contains(a, b).doesNotContain(c);
    assertThat(none).as("the item type is part of the key").doesNotContain(a, b, c);
  }

  @Test
  @DisplayName(
      "T-BC09-I13 AC-BC09-07 the settings row: the last writer by occurredAt wins; an older change delivered later is ignored; an invalid value is REJECTED and the value kept")
  void lastWriterWins() {
    Instant base = Instant.now().plus(Duration.ofHours(1));
    EnvelopeFactory older =
        new EnvelopeFactory(
            Clock.fixed(base, java.time.ZoneOffset.UTC),
            new org.jobsite.buildingblocks.testing.SequentialIdGenerator(0x50000));
    EnvelopeFactory newer =
        new EnvelopeFactory(
            Clock.fixed(base.plusSeconds(60), java.time.ZoneOffset.UTC),
            new org.jobsite.buildingblocks.testing.SequentialIdGenerator(0x60000));
    AdminId admin = new AdminId(UUID.randomUUID());
    var e90 = newer.envelope(new SystemSettingChanged(THRESHOLD_KEY, "90", admin));
    var e60 = older.envelope(new SystemSettingChanged(THRESHOLD_KEY, "60", admin));
    var bad = newer.envelope(new SystemSettingChanged(THRESHOLD_KEY, "abc", admin));

    deliver(BACK_OFFICE, e90);
    awaitInbox(e90, ON_SETTING_CHANGED, "PROCESSED");
    deliver(BACK_OFFICE, e60);
    awaitInbox(e60, ON_SETTING_CHANGED, "PROCESSED");
    deliver(BACK_OFFICE, bad);
    awaitInbox(bad, ON_SETTING_CHANGED, "REJECTED");

    String value =
        jdbc.sql(
                "SELECT setting_value FROM cv_job_analysis.analysis_setting WHERE setting_key = :k")
            .param("k", THRESHOLD_KEY)
            .query(String.class)
            .single();
    assertThat(value).isEqualTo("90");
    assertThat(String.valueOf(inboxRow(bad, ON_SETTING_CHANGED).get("last_error")))
        .contains("CV_JOB_ANALYSIS_INVALID_THRESHOLD")
        .doesNotContain("abc");
  }
}
