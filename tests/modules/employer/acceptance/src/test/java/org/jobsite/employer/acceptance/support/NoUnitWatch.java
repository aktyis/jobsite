package org.jobsite.employer.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Records every place where the government registry was reached while a unit of work (the in-memory
 * stand-in for a transaction, {@code InMemoryBus.insideUnit()}, Q-BC05-P10) was open: the registry
 * fake checks on its own thread, and {@link WatchingExecutor} checks on the thread that submits a
 * registry task (so a parallel check started inside a send is caught too).
 */
public final class NoUnitWatch {

  private BooleanSupplier insideUnit = () -> false;
  private final List<String> violations = new ArrayList<>();

  public void watch(BooleanSupplier insideUnit) {
    this.insideUnit = Objects.requireNonNull(insideUnit);
  }

  void check(String where) {
    if (insideUnit.getAsBoolean()) {
      synchronized (violations) {
        violations.add(where + " while a unit of work was open on " + Thread.currentThread());
      }
    }
  }

  public List<String> violations() {
    synchronized (violations) {
      return List.copyOf(violations);
    }
  }
}
