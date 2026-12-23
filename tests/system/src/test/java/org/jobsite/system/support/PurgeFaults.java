package org.jobsite.system.support;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;

/**
 * Faults of the purger stand-ins ({@link UpstreamStandIns}), per (context, seeker), so a test only
 * affects its own seeker. Without a fault every stand-in acknowledges at once.
 */
public final class PurgeFaults {

  /** What a stand-in does with one #8 delivery. */
  public enum Outcome {
    ACK,
    REJECT,
    THROW
  }

  private record Key(PurgeContext context, UUID seeker) {}

  private final Map<Key, Deque<Outcome>> once = new ConcurrentHashMap<>();
  private final Map<Key, Outcome> always = new ConcurrentHashMap<>();

  /** The next delivery for the seeker is rejected (business Failure → REJECTED), then normal. */
  public void rejectOnce(PurgeContext context, UUID seeker) {
    once.computeIfAbsent(new Key(context, seeker), k -> new ArrayDeque<>()).add(Outcome.REJECT);
  }

  /** Every delivery for the seeker throws until {@link #clear}. */
  public void failAlways(PurgeContext context, UUID seeker) {
    always.put(new Key(context, seeker), Outcome.THROW);
  }

  /** Removes every fault of the seeker in this context. */
  public void clear(PurgeContext context, UUID seeker) {
    Key key = new Key(context, seeker);
    once.remove(key);
    always.remove(key);
  }

  /** Outcome of the next delivery. */
  synchronized Outcome next(PurgeContext context, UUID seeker) {
    Key key = new Key(context, seeker);
    Outcome fixed = always.get(key);
    if (fixed != null) {
      return fixed;
    }
    Deque<Outcome> queue = once.get(key);
    Outcome o = queue == null ? null : queue.poll();
    return o == null ? Outcome.ACK : o;
  }
}
