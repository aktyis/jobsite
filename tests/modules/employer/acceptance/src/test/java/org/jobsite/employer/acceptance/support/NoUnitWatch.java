package org.jobsite.employer.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Records every place where the government registry was reached while a unit of work (the in-memory
 * stand-in for a transaction, {@code InMemoryBus.insideUnit()}, Q-BC05-P10) was open: the registry
 * fake checks on its own thread, and {@link WatchingExecutor} checks on the thread that submits a
 * registry task (so a parallel check started inside a send is caught too). A registry call on a
 * thread that is neither the test thread nor a registry-executor thread is a violation as well.
 */
public final class NoUnitWatch {

  /** Name of the threads of {@link WatchingExecutor}, the injected registry executor. */
  static final String REGISTRY_THREAD = "employer-registry-test";

  private BooleanSupplier insideUnit = () -> false;
  private final Thread testThread = Thread.currentThread();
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

  /**
   * Called by the registry fake on the thread that reaches the registry. Besides the unit check,
   * the call must come from the test thread (that drives the worker) or from a thread of the
   * injected registry executor, whose submissions are checked on the submitting thread. A call from
   * any other thread (e.g. {@code CompletableFuture.supplyAsync} on the common pool, joined inside
   * a send) cannot be proven unit-free and is a violation (test audit S-5).
   */
  void checkRegistryCall(String where) {
    check(where);
    Thread t = Thread.currentThread();
    if (t != testThread && !t.getName().equals(REGISTRY_THREAD)) {
      synchronized (violations) {
        violations.add(where + " on a thread outside the injected registry executor: " + t);
      }
    }
  }

  public List<String> violations() {
    synchronized (violations) {
      return List.copyOf(violations);
    }
  }
}
