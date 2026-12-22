package org.jobsite.matching.infratest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.application.process.RecalculationWorker;
import org.jobsite.matching.contracts.api.MatchingPolicyAdminApi;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.jobsite.matching.domain.repository.MatchingPolicyRepository;
import org.jobsite.matching.domain.repository.PurgedSeekerRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/** BC-11 in a context of its own: no bean cycle, schema migrated and seeded, facades usable. */
@SpringBootTest(
    classes = InfraTestApplication.class,
    properties = {
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.matching.worker.enabled=false",
      "jobsite.matching.weekly-cron=-"
    })
@ActiveProfiles("it")
@Tag("BC-11")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class HostCompositionIT {

  @Autowired RankedResultsReader reader;
  @Autowired MatchingPolicyAdminApi admin;
  @Autowired MatchingPolicyRepository policies;
  @Autowired PurgedSeekerRepository purged;
  @Autowired RecalculationWorker worker;
  @Autowired JdbcClient jdbc;

  @Test
  void contextStartsAndSchemaIsSeeded() {
    assertThat(admin.activePolicy().version()).isPositive();
    assertThat(policies.load().activeVersion().threshold().value()).isEqualTo(60);
    assertThat(purged.isPurged(new JobSeekerId(UUID.randomUUID()))).isFalse();
    assertThat(
            jdbc.sql("SELECT count(*) FROM matching.matching_policy_version")
                .query(Long.class)
                .single())
        .isPositive();
  }

  @Test
  void unknownSeekerHasNothingAndTheWorkerIsIdle() {
    JobSeekerId seeker = new JobSeekerId(UUID.randomUUID());
    assertThat(reader.recommendedJobs(seeker, 5)).isEmpty();
    assertThat(reader.matchPercentages(seeker, List.of(new JobPostingId(UUID.randomUUID()))))
        .isEmpty();
    assertThat(worker.processNext()).isFalse();
  }

  @Test
  void invalidArgumentsAreRejectedBeforeTheBus() {
    JobSeekerId seeker = new JobSeekerId(UUID.randomUUID());
    assertThatThrownBy(() -> reader.recommendedJobs(seeker, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> reader.recommendedJobs(seeker, 51))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
