package org.jobsite.buildingblocks.application.messaging;

import java.util.Objects;
import org.jobsite.buildingblocks.application.ModuleId;

/**
 * One handler subscribed to one event type (Foundations §5.7).
 *
 * @param subscriber subscriber module
 * @param handlerName handler name
 * @param eventType Event Map name
 */
public record Subscription(ModuleId subscriber, String handlerName, String eventType) {

  /** Requires all parts. */
  public Subscription {
    Objects.requireNonNull(subscriber, "subscriber");
    Objects.requireNonNull(handlerName, "handlerName");
    Objects.requireNonNull(eventType, "eventType");
  }
}
