package org.jobsite.jobdiscovery.infrastructure.messaging;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.jobdiscovery.application.command.PercolatorSync;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.springframework.context.SmartLifecycle;

/**
 * Repairs the percolator index from PostgreSQL (Q-BC12-P08): writes every saved search again and
 * deletes documents whose saved search no longer exists. Runs on a daemon thread at a fixed delay;
 * several nodes may run it, every step is idempotent. An exception never cancels the schedule.
 */
public class SavedSearchIndexReconciler implements SmartLifecycle {

  private static final System.Logger LOG =
      System.getLogger(SavedSearchIndexReconciler.class.getName());
  private static final int PAGE = 200;

  private final SavedSearchRepository searches;
  private final SavedSearchQueryIndex index;
  private final PercolatorSync sync;
  private final Duration delay;
  private ScheduledExecutorService thread;

  public SavedSearchIndexReconciler(
      SavedSearchRepository searches,
      SavedSearchQueryIndex index,
      PercolatorSync sync,
      Duration delay) {
    this.searches = Objects.requireNonNull(searches, "searches");
    this.index = Objects.requireNonNull(index, "index");
    this.sync = Objects.requireNonNull(sync, "sync");
    this.delay = Objects.requireNonNull(delay, "delay");
  }

  /** One full pass. */
  public void reconcile() {
    Set<SavedSearchId> known = new HashSet<>();
    for (int offset = 0; ; offset += PAGE) {
      List<SavedSearch> page = searches.findPage(offset, PAGE);
      for (SavedSearch s : page) {
        known.add(s.id());
        index.upsert(sync.documentOf(s));
      }
      if (page.size() < PAGE) {
        break;
      }
    }
    for (int offset = 0; ; offset += PAGE) {
      List<SavedSearchId> page = index.listIds(offset, PAGE);
      for (SavedSearchId id : page) {
        if (!known.contains(id) && searches.findById(id).isEmpty()) {
          index.delete(id);
        }
      }
      if (page.size() < PAGE) {
        break;
      }
    }
  }

  @Override
  public synchronized void start() {
    if (thread != null) {
      return;
    }
    thread =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, "job-discovery-index-reconciler");
          t.setDaemon(true);
          return t;
        });
    var unused =
        thread.scheduleWithFixedDelay(
            this::runOnce, delay.toMillis(), delay.toMillis(), TimeUnit.MILLISECONDS);
  }

  void runOnce() {
    try {
      reconcile();
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING, "index reconciliation failed: " + e.getClass().getName());
    }
  }

  @Override
  public synchronized void stop() {
    if (thread != null) {
      thread.shutdownNow();
      thread = null;
    }
  }

  @Override
  public synchronized boolean isRunning() {
    return thread != null;
  }
}
