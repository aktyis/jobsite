package org.jobsite.employer.acceptance.support;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The registry executor of the harness (Q-BC05-P10b): daemon cached threads; every submission is
 * checked against {@link NoUnitWatch} on the submitting thread.
 */
public final class WatchingExecutor implements Executor {

  private final NoUnitWatch watch;
  private final ExecutorService delegate =
      Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, NoUnitWatch.REGISTRY_THREAD);
        t.setDaemon(true);
        return t;
      });

  public WatchingExecutor(NoUnitWatch watch) {
    this.watch = watch;
  }

  @Override
  public void execute(Runnable command) {
    watch.check("registry task submitted");
    delegate.execute(command);
  }
}
