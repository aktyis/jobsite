package org.jobsite.jobposting.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.jobposting.integration.support.JobPostingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S9 (SAGA-DC-1) — #21d through the kernel inbox and the pause worker on PostgreSQL. */
class EmployerPauseIT extends JobPostingIntegrationTest {

  private long tasks(EmployerId employer) {
    return count(
        "SELECT count(*) FROM job_posting.employer_pause_task WHERE employer_id = ?",
        employer.value());
  }

  /** Makes every insert of a pause task for {@code employer} fail; returns the cleanup. */
  private Runnable failTaskInsert(EmployerId employer) {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION job_posting."
                + fn
                + "() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.employer_id = '"
                + employer.value()
                + "' THEN RAISE EXCEPTION 'it: forced rollback'; END IF; RETURN NEW; END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER "
                + fn
                + " AFTER INSERT ON job_posting.employer_pause_task FOR EACH ROW EXECUTE FUNCTION job_posting."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON job_posting.employer_pause_task").update();
      jdbc.sql("DROP FUNCTION IF EXISTS job_posting." + fn + "()").update();
    };
  }

  @Test
  @DisplayName(
      "T-BC07-I13 AC-BC07-35 T-SAGA-AccountDeactivationCascade-05 a failure after the task insert rolls the #21d inbox transaction back (no task rows, postings ACTIVE); the retry records 3 tasks; two worker instances at once pause each posting exactly once (SKIP LOCKED) with one outbox JobPaused per posting; the #21d reason is not stored")
  void deactivationPausesOncePerPosting() throws Exception {
    Emp e = newEmployer();
    List<JobPostingId> active = List.of(createActive(e), createActive(e), createActive(e));
    JobPostingId draft = createDraft(e, form());
    EventEnvelope<EmployerDeactivated> envelope =
        envelopes.envelope(
            new EmployerDeactivated(e.employerId(), "Banned: complaint by Khalil Nasser"));

    Runnable drop = failTaskInsert(e.employerId());
    try {
      deliver(EMPLOYER, envelope);
      await(Duration.ofSeconds(20))
          .until(() -> {
            var row = inboxRow(envelope, DEACTIVATED_HANDLER);
            return row != null && ((Number) row.get("attempts")).intValue() >= 1;
          });
      assertThat(inboxStatus(envelope, DEACTIVATED_HANDLER)).isNotEqualTo("PROCESSED");
      assertThat(tasks(e.employerId())).isZero();
    } finally {
      drop.run();
    }
    clock.advance(Duration.ofMinutes(1));
    await(Duration.ofSeconds(30))
        .until(() -> "PROCESSED".equals(inboxStatus(envelope, DEACTIVATED_HANDLER)));
    assertThat(tasks(e.employerId())).isEqualTo(3);
    for (JobPostingId id : active) {
      assertThat(status(id)).isEqualTo("ACTIVE");
    }

    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<?>> runs =
          List.of(
              pool.submit(() -> {
                start.await();
                pauseWorker.runOnce();
                return null;
              }),
              pool.submit(() -> {
                start.await();
                pauseWorker.runOnce();
                return null;
              }));
      start.countDown();
      for (Future<?> f : runs) {
        f.get(60, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }
    pauseWorker.runOnce();

    for (JobPostingId id : active) {
      assertThat(status(id)).isEqualTo("PAUSED");
      assertThat(outboxCount("JobPaused", id)).isOne();
      assertThat(
              jdbc.sql(
                      "SELECT reason FROM job_posting.job_posting_status_history"
                          + " WHERE job_posting_id = :id AND to_status = 'PAUSED'")
                  .param("id", id.value())
                  .query(String.class)
                  .single())
          .isEqualTo("EMPLOYER_DEACTIVATED");
    }
    assertThat(status(draft)).isEqualTo("DRAFT");
    assertThat(
            count(
                "SELECT count(*) FROM job_posting.employer_pause_task WHERE employer_id = ?"
                    + " AND status = 'DONE' AND done_at IS NOT NULL",
                e.employerId().value()))
        .isEqualTo(3);
    assertThat(
            count(
                "SELECT count(*) FROM job_posting.job_posting_status_history WHERE reason LIKE ?",
                "%Khalil%"))
        .isZero();

    EventEnvelope<EmployerDeactivated> redelivered =
        envelopes.envelope(new EmployerDeactivated(e.employerId(), "again"));
    deliver(EMPLOYER, redelivered);
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus(redelivered, DEACTIVATED_HANDLER)));
    assertThat(tasks(e.employerId())).isEqualTo(3);
  }
}
