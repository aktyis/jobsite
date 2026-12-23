package org.jobsite.buildingblocks.testing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.ModuleId;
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

  /**
   * One recorded event with the message context it was published under (Q-BC01-P02).
   *
   * @param event the event
   * @param context correlation, causation and actor of the {@link InMemoryBus} send or delivery
   *     that published it; {@code null} when published outside any bus call
   */
  public record Published(IntegrationEvent event, MessageContext context) {

    /** Requires the event. */
    public Published {
      Objects.requireNonNull(event, "event");
    }
  }

  /** Identity holder (no equals), so that equal events recorded twice are undone one by one. */
  private static final class Entry {
    final Published published;

    Entry(Published published) {
      this.published = published;
    }

    IntegrationEvent event() {
      return published.event();
    }
  }

  private final List<Entry> recorded = new ArrayList<>();
  private final ModuleId module;

  /** A recorder usable from any module's handlers. */
  public RecordingEventPublisher() {
    this.module = null;
  }

  /**
   * The recorder of one module: like the production outbox publisher, it throws {@link
   * IllegalStateException} when used while another module's message is handled (review arch N8).
   */
  public RecordingEventPublisher(ModuleId module) {
    this.module = Objects.requireNonNull(module, "module");
  }

  @Override
  public void publish(IntegrationEvent event) {
    Objects.requireNonNull(event, "event");
    UnitOfWork.Frame frame = UnitOfWork.current();
    if (frame != null && frame.kind == UnitOfWork.Kind.QUERY) {
      throw new IllegalStateException("a query handler must not publish events (K-42)");
    }
    if (frame != null && module != null && !frame.module.equals(module)) {
      throw new IllegalStateException(
          "EventPublisher of " + module + " used while handling a message of " + frame.module);
    }
    Entry entry = new Entry(new Published(event, frame != null ? frame.context : null));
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

  /** All recorded events with their message context, in publish order. */
  public List<Published> published() {
    synchronized (recorded) {
      return recorded.stream().map(e -> e.published).toList();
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
