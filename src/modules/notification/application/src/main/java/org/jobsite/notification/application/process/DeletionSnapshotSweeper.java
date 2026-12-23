package org.jobsite.notification.application.process;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.notification.application.command.EraseDeletionSnapshot;
import org.jobsite.notification.application.command.NotificationSettings;
import org.jobsite.notification.domain.repository.DeletionConfirmationRepository;

/** Daily: erases snapshots older than {@code deletion-snapshot-max-days} (INV-BC15-07). */
public final class DeletionSnapshotSweeper {

  private static final System.Logger LOG =
      System.getLogger(DeletionSnapshotSweeper.class.getName());

  private final CommandBus commands;
  private final DeletionConfirmationRepository deletions;
  private final Clock clock;
  private final IdGenerator ids;
  private final NotificationSettings settings;

  public DeletionSnapshotSweeper(
      CommandBus commands,
      DeletionConfirmationRepository deletions,
      Clock clock,
      IdGenerator ids,
      NotificationSettings settings) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.deletions = Objects.requireNonNull(deletions, "deletions");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  /** One run; the log names seeker ids only. */
  public void runOnce() {
    List<JobSeekerId> old =
        deletions.findSweepable(
            clock.instant().minus(Duration.ofDays(settings.deletionSnapshotMaxDays())));
    for (JobSeekerId seeker : old) {
      try {
        Result<?> result =
            commands.send(
                new EraseDeletionSnapshot(seeker), MessageContext.system(ids.newUuid(), null));
        if (result.isFailure()) {
          LOG.log(
              System.Logger.Level.WARNING,
              "snapshot not erased: seekerId=" + seeker.value() + " code=" + result.error().code());
        } else {
          LOG.log(System.Logger.Level.INFO, "deletion snapshot erased: seekerId=" + seeker.value());
        }
      } catch (RuntimeException e) {
        LOG.log(
            System.Logger.Level.WARNING,
            "snapshot erase retried at the next run: seekerId="
                + seeker.value()
                + " error="
                + e.getClass().getSimpleName());
      }
    }
  }
}
