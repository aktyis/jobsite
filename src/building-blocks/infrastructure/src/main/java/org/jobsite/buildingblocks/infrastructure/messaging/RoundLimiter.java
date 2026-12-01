package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Connection budget of the messaging threads (questions.md §L P1-REV-POOL). Shared by the relay and
 * the inbox processor of every module.
 *
 * <pre>
 *   reserve             = max(2, pool / 3)                  connections kept for HTTP requests
 *   maxConcurrentRounds = max(1, (pool - reserve) / 2)      unless jobsite.messaging.max-concurrent-rounds
 *   check               : 2 * maxConcurrentRounds + reserve <= pool (WARN otherwise)
 * </pre>
 *
 * A round holds at most 2 connections at once: an inbox handling transaction plus one nested
 * cross-module send (K-47). The relay holds only one (claim, deliver and mark are separate short
 * transactions). Example: pool 30 (base application.yml) → reserve 10, 10 concurrent rounds; pool
 * 10 (Hikari default) → reserve 3, 3 concurrent rounds.
 */
public final class RoundLimiter {

  private static final Logger log = LoggerFactory.getLogger(RoundLimiter.class);

  private final Semaphore permits;
  private final int maxConcurrentRounds;

  private RoundLimiter(int maxConcurrentRounds) {
    this.maxConcurrentRounds = maxConcurrentRounds;
    this.permits = new Semaphore(maxConcurrentRounds, true);
  }

  /** The limiter for a pool of {@code poolSize} connections. */
  public static RoundLimiter forPool(int poolSize, Integer configuredRounds) {
    if (poolSize < 1) {
      throw new IllegalArgumentException("pool size must be >= 1, was " + poolSize);
    }
    int reserve = reserve(poolSize);
    int rounds = configuredRounds != null ? configuredRounds : defaultRounds(poolSize);
    if (2 * rounds + reserve > poolSize) {
      log.warn(
          "Connection pool of {} is too small for {} concurrent messaging rounds"
              + " (needs 2 x rounds + reserve {} = {}); raise spring.datasource.hikari.maximum-pool-size",
          poolSize,
          rounds,
          reserve,
          2 * rounds + reserve);
    }
    return new RoundLimiter(rounds);
  }

  static int reserve(int poolSize) {
    return Math.max(2, poolSize / 3);
  }

  static int defaultRounds(int poolSize) {
    return Math.max(1, (poolSize - reserve(poolSize)) / 2);
  }

  /** The number of rounds that may run at once. */
  public int maxConcurrentRounds() {
    return maxConcurrentRounds;
  }

  void acquire() throws InterruptedException {
    permits.acquire();
  }

  void release() {
    permits.release();
  }
}
