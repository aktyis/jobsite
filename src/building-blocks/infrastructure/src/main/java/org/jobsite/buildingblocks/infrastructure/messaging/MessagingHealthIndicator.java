package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.ModuleId;
import org.springframework.boot.actuate.health.AbstractHealthIndicator;
import org.springframework.boot.actuate.health.Health;

/**
 * Health contributor {@code messaging} (Foundations §6.3 item 8, §7.5): UP while the relay and the
 * inbox processor run; details: pending outbox rows, pending rows that failed delivery at least
 * once (e.g. unreadable payloads), and DEAD inbox rows (they do not make health DOWN).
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
    Counts counts = counts();
    boolean running = relay.isRunning() && processor.isRunning();
    (running ? builder.up() : builder.down())
        .withDetail("relayRunning", relay.isRunning())
        .withDetail("inboxProcessorRunning", processor.isRunning())
        .withDetail("pendingOutbox", counts.pending())
        .withDetail("failingOutbox", counts.failing())
        .withDetail("deadInbox", counts.dead());
  }

  /** Row counts, cached for {@link #CACHE_NANOS} (the health endpoint is public, review N4). */
  private synchronized Counts counts() {
    long now = System.nanoTime();
    if (cached == null || now - cachedAt > CACHE_NANOS) {
      long pending = 0;
      long failing = 0;
      long dead = 0;
      for (ModuleId m : modules) {
        pending += outbox.countPending(m);
        failing += outbox.countFailing(m);
        dead += inbox.countDeadByHandler(m).values().stream().mapToLong(Long::longValue).sum();
      }
      cached = new Counts(pending, failing, dead);
      cachedAt = now;
    }
    return cached;
  }

  private record Counts(long pending, long failing, long dead) {}

  private static final long CACHE_NANOS = java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
  private Counts cached;
  private long cachedAt;
}
