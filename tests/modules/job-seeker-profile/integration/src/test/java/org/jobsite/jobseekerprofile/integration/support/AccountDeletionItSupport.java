package org.jobsite.jobseekerprofile.integration.support;

import java.time.Duration;
import java.util.Set;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.command.RequestAccountDeletionCommand;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;

/**
 * Helpers of the deletion-saga integration tests: start the process through the real own #8 relay
 * and deliver #46 acks as outbox records of the purging modules.
 */
public abstract class AccountDeletionItSupport extends JobSeekerProfileIntegrationTest {

  protected static final String ACK_HANDLER = "job-seeker-profile.AccountDeletionAckHandler";

  /** The purging module of each context (Event Map #46 publishers). */
  protected static ModuleId source(PurgeContext context) {
    return new ModuleId(
        switch (context) {
          case CVA -> "cv-job-analysis";
          case MR -> "matching";
          case JD -> "job-discovery";
          case ACT -> "activity-tracking";
          case APP -> "application-tracking";
          case IAM -> "identity-access";
          case DLS -> "document-language";
        });
  }

  protected String processState(JobSeekerId id) {
    return jdbc.sql(
            "SELECT state FROM job_seeker_profile.account_deletion WHERE job_seeker_id = :id")
        .param("id", id.value())
        .query(String.class)
        .optional()
        .orElse(null);
  }

  protected long ackRows(JobSeekerId id) {
    return count(
        "SELECT count(*) FROM job_seeker_profile.account_deletion_ack WHERE job_seeker_id = ?",
        id.value());
  }

  /** Requests deletion; waits until the relayed own #8 created the STARTED process row. */
  protected JobSeekerId givenDeletionStarted(JobSeekerId id) {
    assertSuccess(commandBus.send(new RequestAccountDeletionCommand(id, true)));
    await(Duration.ofSeconds(20)).until(() -> processState(id) != null);
    return id;
  }

  protected EventEnvelope<SeekerDataPurged> purged(JobSeekerId id, PurgeContext context) {
    return envelopes.envelope(new SeekerDataPurged(id, context, clock.instant()));
  }

  protected EventEnvelope<SeekerDataPurged> ack(JobSeekerId id, PurgeContext context) {
    EventEnvelope<SeekerDataPurged> envelope = purged(id, context);
    deliver(source(context), envelope);
    return envelope;
  }

  protected void givenAcks(JobSeekerId id, Set<PurgeContext> contexts) {
    long before = ackRows(id);
    for (PurgeContext c : contexts) {
      ack(id, c);
    }
    await(Duration.ofSeconds(20)).until(() -> ackRows(id) == before + contexts.size());
  }
}
