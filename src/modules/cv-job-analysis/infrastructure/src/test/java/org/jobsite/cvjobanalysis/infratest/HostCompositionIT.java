package org.jobsite.cvjobanalysis.infratest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.contracts.api.MatchingProfileReader;
import org.jobsite.cvjobanalysis.contracts.api.ParsedResumeReader;
import org.jobsite.cvjobanalysis.contracts.api.QueryUnderstanding;
import org.jobsite.cvjobanalysis.domain.repository.PurgedSeekerRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/** BC-09 with BC-04 in one context: no bean cycle, schema migrated, facades usable. */
@SpringBootTest(
    classes = InfraTestApplication.class,
    properties = {
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.cv-job-analysis.renormalization.enabled=false"
    })
@ActiveProfiles("it")
@Tag("BC-09")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class HostCompositionIT {

  @Autowired MatchingProfileReader profiles;
  @Autowired ParsedResumeReader resumes;
  @Autowired QueryUnderstanding queries;
  @Autowired PurgedSeekerRepository purged;
  @Autowired JdbcClient jdbc;

  @Test
  void contextStartsWithBothModules() {
    assertThat(profiles).isNotNull();
    assertThat(resumes).isNotNull();
  }

  @Test
  void unknownIdsAreEmpty() {
    assertThat(profiles.findSeekerMatchingProfile(new JobSeekerId(UUID.randomUUID())))
        .isEqualTo(Optional.empty());
    assertThat(resumes.findExtractedFields(UUID.randomUUID())).isEmpty();
  }

  @Test
  void invalidQueriesAreRejectedBeforeTheBus() {
    assertThatThrownBy(() -> queries.expand(" ", Language.EN))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theSettingIsSeededAndSchemaExists() {
    assertThat(
            jdbc.sql(
                    "SELECT setting_value FROM cv_job_analysis.analysis_setting WHERE setting_key = :k")
                .param("k", "cv-job-analysis.low-confidence-threshold")
                .query(String.class)
                .single())
        .isEqualTo("70");
    assertThat(purged.isPurged(new JobSeekerId(UUID.randomUUID()))).isFalse();
  }
}
