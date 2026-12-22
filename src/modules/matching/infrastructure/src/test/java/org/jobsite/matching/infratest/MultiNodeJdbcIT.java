package org.jobsite.matching.infratest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.WeeklyBatchRun;
import org.jobsite.matching.domain.repository.JobMatchingViewRepository;
import org.jobsite.matching.domain.repository.PurgedSeekerRepository;
import org.jobsite.matching.domain.repository.WeeklyBatchRunRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/** The multi-node guarantees of the JDBC adapters, against a real PostgreSQL. */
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
class MultiNodeJdbcIT {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  @Autowired WeeklyBatchRunRepository runs;
  @Autowired PurgedSeekerRepository purged;
  @Autowired JobMatchingViewRepository jobViews;
  @Autowired org.jobsite.matching.domain.repository.MatchRepository matches;
  @Autowired JdbcClient jdbc;
  @Autowired TransactionTemplate tx;

  @Test
  void aWeekIsClaimedByOneNodeAtATimeAndTheLeaseExpires() {
    LocalDate week = LocalDate.of(2031, 1, 6);
    assertThat(runs.tryClaim(week, "node-a", NOW, NOW.plusSeconds(600))).isTrue();
    assertThat(runs.tryClaim(week, "node-b", NOW.plusSeconds(1), NOW.plusSeconds(601))).isFalse();
    assertThat(runs.tryClaim(week, "node-a", NOW.plusSeconds(2), NOW.plusSeconds(602)))
        .as("the owner renews")
        .isTrue();
    assertThat(runs.tryClaim(week, "node-b", NOW.plusSeconds(603), NOW.plusSeconds(1203)))
        .as("an expired lease is taken over")
        .isTrue();
    assertThat(runs.tryClaim(week, "node-a", NOW.plusSeconds(604), NOW.plusSeconds(1204)))
        .isFalse();
  }

  @Test
  void aCompletedWeekCannotBeClaimedAndALateSaveNeverUndoesIt() {
    LocalDate week = LocalDate.of(2031, 1, 13);
    JobSeekerId high = new JobSeekerId(new UUID(9, 9));
    JobSeekerId low = new JobSeekerId(new UUID(1, 1));
    runs.tryClaim(week, "node-a", NOW, NOW.plusSeconds(600));
    runs.save(new WeeklyBatchRun(week, NOW, high, NOW.plusSeconds(30)));
    runs.save(new WeeklyBatchRun(week, NOW, low, null));
    WeeklyBatchRun run = runs.find(week).orElseThrow();
    assertThat(run.completedAt()).isEqualTo(NOW.plusSeconds(30));
    assertThat(run.lastSeekerId()).as("the cursor never moves back").isEqualTo(high);
    assertThat(runs.tryClaim(week, "node-b", NOW.plusSeconds(9999), NOW.plusSeconds(99999)))
        .isFalse();
  }

  @Test
  void purgedAmongAsksOnceAndReturnsOnlyTombstonedSeekers() {
    JobSeekerId gone1 = new JobSeekerId(UUID.randomUUID());
    JobSeekerId gone2 = new JobSeekerId(UUID.randomUUID());
    JobSeekerId present = new JobSeekerId(UUID.randomUUID());
    purged.markPurged(gone1, NOW);
    purged.markPurged(gone2, NOW);
    assertThat(purged.purgedAmong(List.of(gone1, present, gone2)))
        .containsExactlyInAnyOrder(gone1, gone2);
    assertThat(purged.purgedAmong(List.of(present))).isEmpty();
    assertThat(purged.purgedAmong(List.of())).isEmpty();
    assertThat(purged.isPurged(gone1)).isTrue();
    assertThat(purged.isPurged(present)).isFalse();
  }

  @Test
  void aSecondInsertOfTheSamePairFailsOptimisticallyInsteadOfOverwriting() {
    JobSeekerId seeker = new JobSeekerId(UUID.randomUUID());
    JobPostingId job = new JobPostingId(UUID.randomUUID());
    var repo = matches;
    var first = Matches.newMatch(seeker, job, 80);
    var second = Matches.newMatch(seeker, job, 90);
    repo.saveAll(Set.of(first));
    assertThatThrownBy(() -> repo.saveAll(Set.of(second)))
        .isInstanceOf(OptimisticLockingFailureException.class);
    var loaded = repo.findById(first.id()).orElseThrow();
    assertThat(loaded.score().overall()).isEqualTo(80);
    assertThat(loaded.version()).isEqualTo(1);
    assertThat(
            jdbc.sql("SELECT version FROM matching.match WHERE job_seeker_id = :s")
                .param("s", seeker.value())
                .query(Long.class)
                .single())
        .isEqualTo(1L);
    loaded.recalculate(
        Matches.result(95, 2),
        new org.jobsite.matching.domain.model.MatchThreshold(50),
        NOW.plusSeconds(5));
    repo.saveAll(Set.of(loaded));
    assertThat(repo.findById(first.id()).orElseThrow().version()).isEqualTo(2);
    assertThat(repo.findById(first.id()).orElseThrow().score().overall()).isEqualTo(95);
  }

  @Test
  void deactivatingAnEmployerWaitsForAJobThatIsBeingChanged() throws Exception {
    org.jobsite.buildingblocks.sharedkernel.EmployerId employer =
        new org.jobsite.buildingblocks.sharedkernel.EmployerId(UUID.randomUUID());
    JobPostingId job = new JobPostingId(UUID.randomUUID());
    JobMatchingView view =
        JobMatchingView.unpublished(job, NOW)
            .published(employer, NOW)
            .withProfile(
                new JobRequirementProfile(null, null, null, null, null, null, null, null, null),
                1,
                employer,
                NOW);
    jobViews.save(view);
    java.util.concurrent.CountDownLatch locked = new java.util.concurrent.CountDownLatch(1);
    java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
    var holder =
        java.util.concurrent.CompletableFuture.runAsync(() ->
            tx.executeWithoutResult(s -> {
              JobMatchingView read = jobViews.findById(job).orElseThrow();
              locked.countDown();
              await(release);
              // the stale write of a #13 handler: the flag it read
              jobViews.save(read.withProfile(read.profile(), 2, employer, NOW));
            }));
    assertThat(locked.await(30, TimeUnit.SECONDS)).isTrue();
    var deactivation =
        java.util.concurrent.CompletableFuture.supplyAsync(
            () -> tx.execute(s -> jobViews.setEmployerActive(employer, false)));
    Thread.sleep(500);
    assertThat(deactivation).as("waits for the job lock").isNotDone();
    release.countDown();
    holder.get(30, TimeUnit.SECONDS);
    assertThat(deactivation.get(30, TimeUnit.SECONDS)).containsExactly(job);
    JobMatchingView after = jobViews.findById(job).orElseThrow();
    assertThat(after.employerActive()).isFalse();
    assertThat(after.profileVersion()).isEqualTo(2);
  }

  private static void await(java.util.concurrent.CountDownLatch latch) {
    try {
      latch.await(30, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
