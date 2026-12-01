package org.jobsite.kernel.integration.support;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.Query;

/** Commands and queries of the fixture modules (Foundations §5.5). */
public final class FixtureMessages {
  private FixtureMessages() {}

  // ---- kernel-alpha commands

  /** Inserts kernel_alpha.item, publishes AlphaItemCreated, then ends per {@code mode}. */
  public record AlphaCreateItem(UUID itemId, String label, Mode mode) implements Command<UUID> {}

  /** Publishes AlphaStepped(itemId, step) for every step, in order, with publishAll. */
  public record AlphaPublishSteps(String itemId, List<Integer> steps) implements Command<Void> {}

  /** Publishes AlphaNoticed (an event type without subscribers). */
  public record AlphaPublishNotice(String itemId) implements Command<Void> {}

  /**
   * Inserts kernel_alpha.item, sends BetaCreateItem (nested cross-module send), records the
   * callee's Result (or exception) in the {@link ContextProbe}, then ends per {@code alphaMode}.
   */
  public record AlphaCallsBeta(UUID alphaItemId, UUID betaItemId, Mode betaMode, Mode alphaMode)
      implements Command<String> {}

  /** Sends AlphaCreateItem (own module) from inside an alpha handler; records what happens. */
  public record AlphaCallsAlpha(UUID itemId) implements Command<Void> {}

  /** Inserts kernel_alpha.item, then asks BetaItemExists and BetaQueryThatPublishes (nested). */
  public record AlphaAsksBeta(UUID alphaItemId, UUID betaItemId) implements Command<String> {}

  /** Records the MessageContext, then sends BetaContextProbe (nested) with the same key. */
  public record AlphaContextProbe(String key) implements Command<Void> {}

  // ---- kernel-beta commands

  /** Inserts kernel_beta.item, publishes BetaItemCreated, then ends per {@code mode}. */
  public record BetaCreateItem(UUID itemId, Mode mode) implements Command<UUID> {}

  /** Records the MessageContext under "beta:" + key. */
  public record BetaContextProbe(String key) implements Command<Void> {}

  // ---- kernel-beta queries

  /** Whether kernel_beta.item has the row. */
  public record BetaItemExists(UUID itemId) implements Query<Boolean> {}

  /**
   * Reads kernel_alpha.item (test code may cross schemas): true if the row is visible to the
   * query's transaction. Asked nested from an alpha handler that inserted the row and has not
   * committed.
   */
  public record AlphaItemVisible(UUID itemId) implements Query<Boolean> {}

  /** Tries EventPublisher.publish inside a query; returns the thrown exception class name. */
  public record BetaQueryThatPublishes(String itemId) implements Query<String> {}

  /** Tries to INSERT into kernel_beta.item inside a query (must not persist, K-42). */
  public record BetaQueryThatWrites(UUID itemId) implements Query<Boolean> {}

  // ---- never registered

  public record UnregisteredCommand() implements Command<Void> {}

  public record UnregisteredQuery() implements Query<Void> {}
}
