package org.jobsite.backoffice.application.process;

import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jobsite.backoffice.application.command.RetryAdminFollowUp;
import org.jobsite.backoffice.domain.repository.AdminFollowUpRepository;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;

/**
 * Q-SAGA-03: retries the due IAM follow-ups, one command per row so each attempt is its own
 * transaction (a failure of one row never blocks the others). Driven by a scheduler.
 */
public final class AdminFollowUpRetrier {

  private static final System.Logger LOG = System.getLogger(AdminFollowUpRetrier.class.getName());

  private final AdminFollowUpRepository followUps;
  private final CommandBus commands;
  private final Clock clock;
  private final IdGenerator ids;
  private final Duration retryInterval;
  private final Duration giveUpAfter;
  private final int batch;

  public AdminFollowUpRetrier(
      AdminFollowUpRepository followUps,
      CommandBus commands,
      Clock clock,
      IdGenerator ids,
      Duration retryInterval,
      Duration giveUpAfter,
      int batch) {
    this.followUps = followUps;
    this.commands = commands;
    this.clock = clock;
    this.ids = ids;
    this.retryInterval = retryInterval;
    this.giveUpAfter = giveUpAfter;
    this.batch = batch;
  }

  /** One pass: the due follow-ups (at most one batch) are attempted once each. */
  public void run() {
    List<UUID> due = followUps.findDueIds(clock.instant(), batch);
    for (UUID id : due) {
      try {
        commands.send(
            new RetryAdminFollowUp(id, retryInterval, giveUpAfter),
            MessageContext.system(ids.newUuid(), null));
      } catch (RuntimeException e) {
        LOG.log(
            Level.WARNING,
            "FOLLOW_UP_RETRY_ERROR followUp=" + id + " error=" + e.getClass().getSimpleName());
      }
    }
  }
}
