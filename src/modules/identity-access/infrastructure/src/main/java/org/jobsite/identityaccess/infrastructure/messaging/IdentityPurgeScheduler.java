package org.jobsite.identityaccess.infrastructure.messaging;

import java.util.Objects;
import org.jobsite.identityaccess.application.process.IdentityPurgeRunner;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Completes due identity purges (Saga 1 step 3g-ii, Q-BC01-P05): every minute by default; each
 * account is claimed with {@code FOR UPDATE SKIP LOCKED}, so concurrent instances purge it once.
 */
public class IdentityPurgeScheduler {

  private final IdentityPurgeRunner runner;

  public IdentityPurgeScheduler(IdentityPurgeRunner runner) {
    this.runner = Objects.requireNonNull(runner, "runner");
  }

  /** One run; returns the number of accounts purged. */
  @Scheduled(
      fixedDelayString = "${jobsite.identity-access.purge-interval:60s}",
      initialDelayString = "${jobsite.identity-access.purge-interval:60s}")
  public int run() {
    return runner.run();
  }
}
