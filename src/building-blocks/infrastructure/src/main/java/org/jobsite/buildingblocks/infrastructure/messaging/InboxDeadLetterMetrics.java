package org.jobsite.buildingblocks.infrastructure.messaging;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.internal.HandlerRegistry;

/**
 * Gauge {@code jobsite.inbox.dead{module,handler}} (Foundations §6.3 item 8): DEAD inbox rows per
 * subscribing handler, read from the database when the gauge is sampled.
 */
public final class InboxDeadLetterMetrics implements MeterBinder {

  private final HandlerRegistryProvider handlers;
  private final JdbcInboxStore inbox;

  /** Creates the binder. */
  public InboxDeadLetterMetrics(HandlerRegistryProvider handlers, JdbcInboxStore inbox) {
    this.handlers = Objects.requireNonNull(handlers, "handlers");
    this.inbox = Objects.requireNonNull(inbox, "inbox");
  }

  @Override
  public void bindTo(MeterRegistry registry) {
    for (HandlerRegistry.EventRoute route : handlers.registry().allSubscriptions()) {
      ModuleId module = route.module();
      String handler = route.handler().name();
      Gauge.builder("jobsite.inbox.dead", () -> count(module, handler))
          .description("DEAD inbox rows (dead letters) per subscribing handler")
          .tag("module", module.folder())
          .tag("handler", handler)
          .register(registry);
    }
  }

  private double count(ModuleId module, String handler) {
    try {
      return deadByHandler(module).getOrDefault(handler, 0L);
    } catch (RuntimeException e) {
      return Double.NaN;
    }
  }

  /** One {@code GROUP BY} per module per 5 s, shared by its handlers' gauges (review N4). */
  private Map<String, Long> deadByHandler(ModuleId module) {
    long now = System.nanoTime();
    Cached c = cache.get(module);
    if (c == null || now - c.at() > CACHE_NANOS) {
      c = new Cached(inbox.countDeadByHandler(module), now);
      cache.put(module, c);
    }
    return c.counts();
  }

  private record Cached(Map<String, Long> counts, long at) {}

  private static final long CACHE_NANOS = TimeUnit.SECONDS.toNanos(5);
  private final Map<ModuleId, Cached> cache = new ConcurrentHashMap<>();
}
