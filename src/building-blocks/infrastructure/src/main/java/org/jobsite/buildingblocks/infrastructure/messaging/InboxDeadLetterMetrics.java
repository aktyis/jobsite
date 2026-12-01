package org.jobsite.buildingblocks.infrastructure.messaging;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.Objects;
import org.jobsite.buildingblocks.application.HandlerRegistry;
import org.jobsite.buildingblocks.application.ModuleId;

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
      return inbox.countDeadByHandler(module).getOrDefault(handler, 0L);
    } catch (RuntimeException e) {
      return Double.NaN;
    }
  }
}
