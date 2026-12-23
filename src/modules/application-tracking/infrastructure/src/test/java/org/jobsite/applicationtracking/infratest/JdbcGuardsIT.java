package org.jobsite.applicationtracking.infratest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jobsite.applicationtracking.domain.model.ApplicantVisibility;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.applicationtracking.domain.model.PendingJobClosure;
import org.jobsite.applicationtracking.domain.repository.ApplicantVisibilityRepository;
import org.jobsite.applicationtracking.domain.repository.PendingJobClosureRepository;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** SQL-level guards on the real database (fix loop 1: S2, N3). */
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
class JdbcGuardsIT {

  private static final Instant T0 = Instant.parse("2026-03-01T10:00:00Z");

  @Autowired ApplicantVisibilityRepository visibility;
  @Autowired PendingJobClosureRepository closures;

  @Test
  void anOlderOrEqualVisibilityWriteNeverOverwritesTheRow() {
    JobSeekerId seeker = new JobSeekerId(UUID.randomUUID());
    visibility.save(new ApplicantVisibility(seeker, true, T0));

    visibility.save(new ApplicantVisibility(seeker, false, T0.minusSeconds(5)));
    assertThat(visibility.find(seeker).orElseThrow().hidden()).isTrue();

    visibility.save(new ApplicantVisibility(seeker, false, T0));
    assertThat(visibility.find(seeker).orElseThrow().hidden()).isTrue();
    assertThat(visibility.find(seeker).orElseThrow().changedAt()).isEqualTo(T0);

    visibility.save(new ApplicantVisibility(seeker, false, T0.plusSeconds(1)));
    ApplicantVisibility now = visibility.find(seeker).orElseThrow();
    assertThat(now.hidden()).isFalse();
    assertThat(now.changedAt()).isEqualTo(T0.plusSeconds(1));
  }

  @Test
  void aSecondClosureRequestForTheSameJobKeepsTheFirstReason() {
    JobPostingId job = new JobPostingId(UUID.randomUUID());
    closures.upsert(new PendingJobClosure(job, ClosureReason.JOB_EXPIRED, T0));
    closures.upsert(new PendingJobClosure(job, ClosureReason.JOB_SUSPENDED, T0.plusSeconds(9)));

    PendingJobClosure stored =
        closures.findAll().stream()
            .filter(c -> c.jobPostingId().equals(job))
            .findFirst()
            .orElseThrow();
    assertThat(stored.reason()).isEqualTo(ClosureReason.JOB_EXPIRED);
    assertThat(stored.requestedAt()).isEqualTo(T0);
    closures.delete(job);
  }
}
