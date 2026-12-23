package org.jobsite.buildingblocks.domain;

import java.util.Objects;

/**
 * Base class of entities (Foundations §5.1): identity-based equality.
 *
 * <ul>
 *   <li>K-01: the id is never {@code null}.
 *   <li>K-02: two entities are equal iff they have the same concrete class and equal ids; {@code
 *       hashCode} depends on the id only.
 * </ul>
 *
 * @param <ID> the identity type
 */
public abstract class Entity<ID extends Identifier> {

  private final ID id;

  /**
   * Creates the entity with its identity.
   *
   * @throws NullPointerException if {@code id} is {@code null} (K-01)
   */
  protected Entity(ID id) {
    this.id = Objects.requireNonNull(id, "id");
  }

  /** The identity; never {@code null}. */
  public final ID id() {
    return id;
  }

  @Override
  @SuppressWarnings("EqualsGetClass") // K-02: equal only for the same concrete class
  public final boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || o.getClass() != getClass()) {
      return false;
    }
    return id.equals(((Entity<?>) o).id);
  }

  @Override
  public final int hashCode() {
    return id.hashCode();
  }

  @Override
  public String toString() {
    return getClass().getSimpleName() + "[" + id + "]";
  }
}
