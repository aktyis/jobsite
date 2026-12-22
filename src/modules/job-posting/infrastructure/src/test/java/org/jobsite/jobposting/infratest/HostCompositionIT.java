package org.jobsite.jobposting.infratest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance;
import org.jobsite.jobposting.domain.repository.EmployerPauseTaskRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/** BC-07 with BC-08 in one context (arch review B1) and the pause-task re-arm (INV-BC07-10). */
@SpringBootTest(
    classes = InfraTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.jobposting.expiry.cron=-"
    })
@ActiveProfiles("it")
@Tag("BC-07")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class HostCompositionIT {

  @Autowired JobPostingSchemaCompliance compliance;
  @Autowired EmployerPauseTaskRepository tasks;
  @Autowired JdbcClient jdbc;

  @Test
  void contextStartsWithBothModulesAndServesTheStandardSchema() {
    assertThat(compliance.standardSchema().fields()).hasSize(20);
  }

  @Test
  void aFinishedPauseTaskIsReArmedByTheNextDeactivation() {
    EmployerId employer = new EmployerId(UUID.randomUUID());
    JobPostingId posting = new JobPostingId(UUID.randomUUID());
    Instant t0 = Instant.parse("2026-05-01T08:00:00Z");

    assertThat(tasks.addIfAbsent(employer, posting, t0)).isTrue();
    assertThat(tasks.addIfAbsent(employer, posting, t0.plusSeconds(1)))
        .as("a PENDING task is not duplicated")
        .isFalse();
    assertThat(tasks.findPending(1000)).contains(posting);

    tasks.recordFailure(posting);
    assertThat(tasks.lockPending(posting)).isTrue();
    tasks.markDone(posting, t0.plusSeconds(2));
    assertThat(tasks.findPending(1000)).doesNotContain(posting);

    // reactivated, resumed by the owner, deactivated again
    assertThat(tasks.addIfAbsent(employer, posting, t0.plusSeconds(3))).isTrue();
    assertThat(tasks.findPending(1000)).contains(posting);
    assertThat(
            jdbc.sql(
                    "SELECT attempts FROM job_posting.employer_pause_task WHERE job_posting_id = :p")
                .param("p", posting.value())
                .query(Integer.class)
                .single())
        .isZero();
  }
}
