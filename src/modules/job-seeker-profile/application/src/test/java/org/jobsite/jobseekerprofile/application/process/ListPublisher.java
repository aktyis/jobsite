package org.jobsite.jobseekerprofile.application.process;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;

/** Keeps every published event. */
final class ListPublisher implements EventPublisher {

  final List<IntegrationEvent> events = new ArrayList<>();

  @Override
  public void publish(IntegrationEvent event) {
    events.add(event);
  }

  @Override
  public void publishAll(Collection<? extends IntegrationEvent> all) {
    events.addAll(all);
  }

  <E> List<E> of(Class<E> type) {
    return events.stream().filter(type::isInstance).map(type::cast).toList();
  }
}
