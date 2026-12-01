package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.Objects;
import java.util.function.Consumer;
import org.jobsite.buildingblocks.application.ModuleId;

/**
 * Wake-up signals between the publisher, the relay and the inbox processor (Foundations §6.2 item
 * 4). A signal only wakes the polling thread; it never does the work on the signalling thread
 * (questions.md §K P1-KRN-C4). Breaks the bean cycle publisher → relay → transport → processor →
 * handlers → publisher.
 */
public final class MessagingSignals {

  private volatile Consumer<ModuleId> outboxListener = m -> {};
  private volatile Consumer<ModuleId> inboxListener = m -> {};

  /** A transaction that appended to the module's outbox committed. */
  public void outboxCommitted(ModuleId module) {
    outboxListener.accept(module);
  }

  /** Rows were committed into the module's inbox. */
  public void inboxReceived(ModuleId module) {
    inboxListener.accept(module);
  }

  void onOutboxCommitted(Consumer<ModuleId> listener) {
    this.outboxListener = Objects.requireNonNull(listener, "listener");
  }

  void onInboxReceived(Consumer<ModuleId> listener) {
    this.inboxListener = Objects.requireNonNull(listener, "listener");
  }
}
