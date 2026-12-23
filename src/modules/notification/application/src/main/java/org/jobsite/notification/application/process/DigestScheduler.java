package org.jobsite.notification.application.process;

import java.util.List;
import java.util.Objects;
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
   * One run: every recipient with items, in batches, until none is left (or a batch is all
   * failures).
   */
  public void runOnce() {
    List<UserAccountId> recipients = items.claimPendingRecipients(settings.digestBatch());
    for (UserAccountId recipient : recipients) {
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
        }
      } catch (RuntimeException e) {
        LOG.log(
            System.Logger.Level.WARNING,
            "digest retried at the next run: recipientId="
                + recipient.value()
                + " error="
                + e.getClass().getSimpleName());
      }
    }
  }
}
