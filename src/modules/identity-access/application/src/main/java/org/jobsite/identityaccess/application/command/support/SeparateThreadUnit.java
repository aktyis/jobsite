package org.jobsite.identityaccess.application.command.support;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Default {@link IndependentUnit} without a transaction manager: runs the work on a fresh thread
 * and waits for it, so the work is outside the caller's thread-bound unit of work (the in-memory
 * bus discards only what was recorded on the caller's frame).
 */
public final class SeparateThreadUnit implements IndependentUnit {

  @Override
  public <T> T run(Supplier<T> work) {
    AtomicReference<T> value = new AtomicReference<>();
    AtomicReference<Throwable> failure = new AtomicReference<>();
    Thread thread =
        Thread.ofPlatform()
            .name("identity-access-independent-unit")
            .unstarted(() -> {
              try {
                value.set(work.get());
              } catch (Throwable t) {
                failure.set(t);
              }
            });
    thread.start();
    try {
      thread.join();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("interrupted while waiting for an independent unit", e);
    }
    Throwable t = failure.get();
    if (t instanceof RuntimeException re) {
      throw re;
    }
    if (t instanceof Error err) {
      throw err;
    }
    if (t != null) {
      throw new IllegalStateException(t);
    }
    return value.get();
  }
}
