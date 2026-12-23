package org.jobsite.applicationtracking.infratest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jobsite.applicationtracking.application.process.ApplicationClosureWorker;
import org.jobsite.applicationtracking.contracts.api.ApplicationReader;
import org.jobsite.applicationtracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.applicationtracking.infrastructure.messaging.ApplicationClosureScheduler;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/** BC-13 in a context of its own: no bean cycle, schema migrated, facades usable. */
@SpringBootTest(
    classes = InfraTestApplication.class,
    properties = {
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.application-tracking.closure.enabled=false"
    })
@ActiveProfiles("it")
@Tag("BC-13")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class HostCompositionIT {

  @Autowired ApplicationReader reader;
  @Autowired PurgedSeekerRepository purged;
  @Autowired ApplicationClosureWorker worker;
  @Autowired ApplicationClosureScheduler scheduler;
  @Autowired JdbcClient jdbc;

  @Test
  void contextStartsAndSchemaIsMigrated() {
    assertThat(
            jdbc.sql(
                    "SELECT count(*) FROM information_schema.tables"
                        + " WHERE table_schema = 'application_tracking' AND table_name IN"
                        + " ('application', 'application_status_change', 'profile_snapshot',"
                        + " 'pending_job_closure', 'applicant_visibility', 'purged_seeker')")
                .query(Long.class)
                .single())
        .isEqualTo(6L);
  }

  @Test
  void unknownThingsAreEmptyAndTheWorkerIsIdle() {
    assertThat(reader.findById(UUID.randomUUID())).isEmpty();
    assertThat(purged.isPurged(new JobSeekerId(UUID.randomUUID()))).isFalse();
    worker.runOnce();
  }

  @Test
  void theSchedulerStaysStoppedWhenDisabled() {
    assertThat(scheduler.isRunning()).isFalse();
  }
}
