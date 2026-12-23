package org.jobsite.notification.application.process;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.application.command.NotificationSettings;
import org.jobsite.notification.application.command.SendDigest;
import org.jobsite.notification.domain.repository.DigestItemRepository;

/** Daily: one digest delivery per recipient with undigested items (BC15-Q07). */
public final class DigestScheduler {

  private static final System.Logger LOG = System.getLogger(DigestScheduler.class.getName());

  private final CommandBus commands;
  private final DigestItemRepository items;
  private final IdGenerator ids;
  private final NotificationSettings settings;

  public DigestScheduler(
      CommandBus commands,
      DigestItemRepository items,
      IdGenerator ids,
      NotificationSettings settings) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.items = Objects.requireNonNull(items, "items");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  /**
   * One run: batches of recipients with undigested items until none is left, at most {@code
   * maxDigestBatches} batches. A recipient whose digest failed is not retried within the run, and a
   * batch that holds only such recipients ends the run.
   */
  public void runOnce() {
    Set<UserAccountId> failed = new HashSet<>();
    for (int batch = 0; batch < settings.maxDigestBatches(); batch++) {
      List<UserAccountId> recipients = items.claimPendingRecipients(settings.digestBatch());
      boolean progress = false;
      for (UserAccountId recipient : recipients) {
        if (failed.contains(recipient)) {
          continue;
        }
        if (send(recipient)) {
          progress = true;
        } else {
          failed.add(recipient);
        }
      }
      if (!progress) {
        return;
      }
    }
  }

  private boolean send(UserAccountId recipient) {
    try {
      Result<?> result =
          commands.send(new SendDigest(recipient), MessageContext.system(ids.newUuid(), null));
      if (result.isFailure()) {
        LOG.log(
            System.Logger.Level.WARNING,
            "digest not created: recipientId="
                + recipient.value()
                + " code="
                + result.error().code());
        return false;
      }
      return true;
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "digest retried at the next run: recipientId="
              + recipient.value()
              + " error="
              + e.getClass().getSimpleName());
      return false;
    }
  }
}
