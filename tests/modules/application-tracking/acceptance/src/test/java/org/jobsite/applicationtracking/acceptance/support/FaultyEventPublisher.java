package org.jobsite.applicationtracking.acceptance.support;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;

/** Publisher that can be told to throw for one event type (T-BC13-A15); else it delegates. */
public final class FaultyEventPublisher implements EventPublisher {

  private final EventPublisher delegate;
  private final Set<Class<?>> failing = new HashSet<>();

  public FaultyEventPublisher(EventPublisher delegate) {
    this.delegate = delegate;
  }

  public void failOn(Class<? extends IntegrationEvent> type) {
    failing.add(type);
  }

  public void heal() {
    failing.clear();
  }

  @Override
  public void publish(IntegrationEvent event) {
    if (failing.contains(event.getClass())) {
      throw new IllegalStateException("event publisher is down (test)");
    }
    delegate.publish(event);
  }

  @Override
  public void publishAll(Collection<? extends IntegrationEvent> events) {
    events.forEach(this::publish);
  }
}
