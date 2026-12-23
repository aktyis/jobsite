package org.jobsite.buildingblocks.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Base class of aggregate roots (Foundations §5.1). Collects the domain events raised by the
 * aggregate and carries the optimistic-lock version read from persistence.
 *
 * <ul>
 *   <li>K-03: {@link #raise(DomainEvent)} rejects {@code null}; events are kept in call order.
 *   <li>K-04: {@link #domainEvents()} is an unmodifiable snapshot and does not clear.
 *   <li>K-05: {@link #pullDomainEvents()} returns the events in order and clears them.
 *   <li>K-06: {@link #version()} is 0 for a new aggregate; only rehydration sets it. Persistence,
 *       never the domain, increments the stored version.
 * </ul>
 *
 * <p>Not thread-safe: an aggregate instance belongs to one transaction.
 *
 * @param <ID> the identity type
 */
public abstract class AggregateRoot<ID extends Identifier> extends Entity<ID> {

  private final List<DomainEvent> events = new ArrayList<>();
  private final long version;

  /** A new aggregate (version 0). */
  protected AggregateRoot(ID id) {
    this(id, 0L);
  }

  /**
   * Rehydrates an aggregate from persistence with its stored version.
   *
   * @throws NullPointerException if {@code id} is {@code null}
   * @throws IllegalArgumentException if {@code version} is negative
   */
  protected AggregateRoot(ID id, long version) {
    super(id);
    if (version < 0) {
      throw new IllegalArgumentException("version must be >= 0, was " + version);
    }
    this.version = version;
  }

  /**
   * Records a domain event (K-03).
   *
   * @throws NullPointerException if {@code event} is {@code null}
   */
  protected final void raise(DomainEvent event) {
    events.add(Objects.requireNonNull(event, "event"));
  }

  /** Unmodifiable snapshot of the raised events, in raise order (K-04). */
  public final List<DomainEvent> domainEvents() {
    return List.copyOf(events);
  }

  /** Returns the raised events in raise order and clears them (K-05). */
  public final List<DomainEvent> pullDomainEvents() {
    List<DomainEvent> pulled = List.copyOf(events);
    events.clear();
    return pulled;
  }

  /** The version read from persistence; 0 for a new aggregate (K-06). */
  public final long version() {
    return version;
  }
}
