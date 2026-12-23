package org.jobsite.identityaccess.application.process;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * The scheduled part of Saga 1 step 3g-ii (Q-BC01-P05): sends one top-level {@link
 * CompleteIdentityPurgeCommand} per due account, under the #8 correlation and with the first #8
 * eventId as causation (K-48, Q-BC01-P02). One failing account does not stop the others.
 */
public final class IdentityPurgeRunner {

  /** Accounts per run. */
  public static final int BATCH = 50;

  private static final System.Logger LOG = System.getLogger(IdentityPurgeRunner.class.getName());

  private final IdentityToolkit kit;
  private final CommandBus commands;

  public IdentityPurgeRunner(IdentityToolkit kit, CommandBus commands) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.commands = Objects.requireNonNull(commands, "commands");
  }

  /** Completes every due purge; returns the number of accounts purged now. */
  public int run() {
    List<UserAccount> due = kit.accounts().findPurgeDue(kit.now(), BATCH);
    int purged = 0;
    for (UserAccount account : due) {
      try {
        var result =
            commands.send(
                new CompleteIdentityPurgeCommand(account.id()), context(account, kit.ids()));
        if (result.isSuccess()) {
          purged++;
        } else {
          LOG.log(
              System.Logger.Level.WARNING,
              "identity purge of {0} not completed: {1}",
              account.id(),
              result.error().code());
        }
      } catch (RuntimeException e) {
        LOG.log(
            System.Logger.Level.WARNING,
            "identity purge of " + account.id() + " failed: " + e.getClass().getName());
      }
    }
    return purged;
  }

  private static MessageContext context(UserAccount account, IdGenerator ids) {
    UUID correlation =
        account.purgeCorrelationId() != null ? account.purgeCorrelationId() : ids.newUuid();
    return MessageContext.system(correlation, account.purgeCausationEventId());
  }
}
