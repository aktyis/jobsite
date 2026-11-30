package org.jobsite.kernel.integration.support;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Scripted outcomes and invocation counts for the fixture event handlers, keyed by (handler name,
 * aggregate id). Every test uses fresh aggregate ids, so tests do not interfere.
 */
public final class HandlerScript {

  private final Map<String, Deque<Outcome>> outcomes = new ConcurrentHashMap<>();
  private final Map<String, AtomicInteger> invocations = new ConcurrentHashMap<>();

  private static String key(String handlerName, String aggregateId) {
    return handlerName + "|" + aggregateId;
  }

  /**
   * The next invocations of the handler for this aggregate end with these outcomes, then SUCCEED.
   */
  public void script(String handlerName, String aggregateId, Outcome... next) {
    Deque<Outcome> queue =
        outcomes.computeIfAbsent(key(handlerName, aggregateId), k -> new ArrayDeque<>());
    synchronized (queue) {
      for (Outcome o : next) {
        queue.addLast(o);
      }
    }
  }

  Outcome next(String handlerName, String aggregateId) {
    Deque<Outcome> queue = outcomes.get(key(handlerName, aggregateId));
    if (queue == null) {
      return Outcome.SUCCEED;
    }
    synchronized (queue) {
      Outcome o = queue.pollFirst();
      return o == null ? Outcome.SUCCEED : o;
    }
  }

  void invoked(String handlerName, String aggregateId) {
    invocations
        .computeIfAbsent(key(handlerName, aggregateId), k -> new AtomicInteger())
        .incrementAndGet();
  }

  /** All invocations, including those whose transaction was rolled back. */
  public int invocations(String handlerName, String aggregateId) {
    AtomicInteger n = invocations.get(key(handlerName, aggregateId));
    return n == null ? 0 : n.get();
  }
}
