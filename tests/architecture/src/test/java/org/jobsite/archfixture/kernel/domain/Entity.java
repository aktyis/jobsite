package org.jobsite.archfixture.kernel.domain;

import java.util.Objects;

public abstract class Entity<I extends Identifier> {
  private final I id;

  protected Entity(I id) {
    this.id = Objects.requireNonNull(id);
  }

  public final I id() {
    return id;
  }
}
