package org.jobsite.buildingblocks.testing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;

/**
 * {@link EventPublisher} that records the published events in order (Foundations §5.9, §10.3).
 *
 * <p>Inside an {@link InMemoryBus} send, recorded events belong to that send: if the handler
 * returns a {@code Failure} or throws, the bus discards exactly the events recorded during that
 * send (the in-memory "rollback"); events of a nested cross-module send that succeeded are kept
 * (K-47). Publishing inside an {@code InMemoryBus} ask throws {@link IllegalStateException} (K-42).
 * Outside any bus call, events are simply recorded.
 */
public final class RecordingEventPublisher implements EventPublisher {

  /** Identity wrapper, so that equal events recorded twice are undone one by one. */
  private record Entry(IntegrationEvent event) {
    @Override
    public boolean equals(Object o) {
      return this == o;
    }

    @Override
    public int hashCode() {
      return System.identityHashCode(this);
    }
  }

  private final List<Entry> recorded = new ArrayList<>();

  @Override
  public void publish(IntegrationEvent event) {
    Objects.requireNonNull(event, "event");
    UnitOfWork.Frame frame = UnitOfWork.current();
    if (frame != null && frame.kind == UnitOfWork.Kind.QUERY) {
      throw new IllegalStateException("a query handler must not publish events (K-42)");
    }
    Entry entry = new Entry(event);
    synchronized (recorded) {
      recorded.add(entry);
    }
    if (frame != null) {
      frame.onRollback(() -> {
        synchronized (recorded) {
          recorded.remove(entry);
        }
      });
    }
  }

  @Override
  public void publishAll(Collection<? extends IntegrationEvent> events) {
    Objects.requireNonNull(events, "events");
    events.forEach(this::publish);
  }

  /** All recorded events, in publish order. */
  public List<IntegrationEvent> events() {
    synchronized (recorded) {
      return recorded.stream().map(Entry::event).toList();
    }
  }

  /** The recorded events of one type, in publish order. */
  public <E extends IntegrationEvent> List<E> eventsOfType(Class<E> type) {
    Objects.requireNonNull(type, "type");
    return events().stream().filter(type::isInstance).map(type::cast).toList();
  }

  /** Forgets every recorded event. */
  public void clear() {
    synchronized (recorded) {
      recorded.clear();
    }
  }
}
