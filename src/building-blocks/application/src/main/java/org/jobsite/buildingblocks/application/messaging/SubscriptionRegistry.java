package org.jobsite.buildingblocks.application.messaging;

import java.util.List;

/** Who subscribes to what; built from all HandlerSets at startup (Foundations §5.7). */
public interface SubscriptionRegistry {

  /** The subscriptions of an event type (empty if none). */
  List<Subscription> subscribersOf(String eventType);
}
