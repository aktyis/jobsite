package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.ModuleId;
import org.springframework.boot.actuate.health.AbstractHealthIndicator;
import org.springframework.boot.actuate.health.Health;

/**
 * Health contributor {@code messaging} (Foundations §6.3 item 8, §7.5): UP while the relay and the
 * inbox processor run; details: pending outbox rows and DEAD inbox rows (dead letters do not make
 * health DOWN).
 */
public final class MessagingHealthIndicator extends AbstractHealthIndicator {

  private final List<ModuleId> modules;
  private final JdbcOutboxStore outbox;
  private final JdbcInboxStore inbox;
  private final OutboxRelay relay;
  private final InboxProcessor processor;

  /** Creates the indicator. */
  public MessagingHealthIndicator(
      List<ModuleId> modules,
      JdbcOutboxStore outbox,
      JdbcInboxStore inbox,
      OutboxRelay relay,
      InboxProcessor processor) {
    super("messaging health check failed");
    this.modules = List.copyOf(modules);
    this.outbox = Objects.requireNonNull(outbox, "outbox");
    this.inbox = Objects.requireNonNull(inbox, "inbox");
    this.relay = Objects.requireNonNull(relay, "relay");
    this.processor = Objects.requireNonNull(processor, "processor");
  }

  @Override
  protected void doHealthCheck(Health.Builder builder) {
    long pending = 0;
    long dead = 0;
    for (ModuleId m : modules) {
      pending += outbox.countPending(m);
      dead += inbox.countDeadByHandler(m).values().stream().mapToLong(Long::longValue).sum();
    }
    boolean running = relay.isRunning() && processor.isRunning();
    (running ? builder.up() : builder.down())
        .withDetail("relayRunning", relay.isRunning())
        .withDetail("inboxProcessorRunning", processor.isRunning())
        .withDetail("pendingOutbox", pending)
        .withDetail("deadInbox", dead);
  }
}
