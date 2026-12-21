package org.jobsite.employer.infrastructure.adapter;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded daemon pool for the government registry calls (Q-BC05-P10); deliberately not a {@code
 * java.util.concurrent.Executor} bean, so Spring's default task executor is unaffected.
 */
public final class RegistryExecutor implements AutoCloseable {

  private final ThreadPoolExecutor pool;

  public RegistryExecutor(int threads) {
    AtomicInteger n = new AtomicInteger();
    this.pool =
        new ThreadPoolExecutor(
            threads,
            threads,
            60,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(threads * 20),
            r -> {
              Thread t = new Thread(r, "employer-registry-" + n.incrementAndGet());
              t.setDaemon(true);
              return t;
            },
            new ThreadPoolExecutor.CallerRunsPolicy());
    this.pool.allowCoreThreadTimeOut(true);
  }

  public Executor executor() {
    return pool;
  }

  @Override
  public void close() {
    pool.shutdownNow();
  }
}
