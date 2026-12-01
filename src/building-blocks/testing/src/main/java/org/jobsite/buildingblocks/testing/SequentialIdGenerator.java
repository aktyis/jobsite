package org.jobsite.buildingblocks.testing;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.buildingblocks.domain.IdGenerator;

/**
 * Deterministic {@link IdGenerator} (Foundations §5.9): {@code
 * 00000000-0000-4000-8000-000000000001}, {@code ...0002}, ... Two generators created alike yield
 * the same sequence.
 */
public final class SequentialIdGenerator implements IdGenerator {

  private static final long MOST_SIGNIFICANT = 0x0000_0000_0000_4000L; // version 4 nibble
  private static final long VARIANT = 0x8000_0000_0000_0000L; // RFC 4122 variant

  private final AtomicLong next;

  /** Starts at 1. */
  public SequentialIdGenerator() {
    this(1);
  }

  /** Starts at {@code first} (at least 0). */
  public SequentialIdGenerator(long first) {
    if (first < 0) {
      throw new IllegalArgumentException("first must be >= 0, was " + first);
    }
    this.next = new AtomicLong(first);
  }

  @Override
  public UUID newUuid() {
    return new UUID(MOST_SIGNIFICANT, VARIANT | next.getAndIncrement());
  }
}
