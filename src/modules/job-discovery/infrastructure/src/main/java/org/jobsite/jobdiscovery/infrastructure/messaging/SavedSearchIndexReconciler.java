package org.jobsite.jobdiscovery.infrastructure.messaging;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.jobdiscovery.application.command.PercolatorSync;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchQueryDocument;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.springframework.context.SmartLifecycle;

/**
 * Repairs the percolator index from PostgreSQL (Q-BC12-P08). It reads the stored fingerprints with
 * {@code search_after} (no 10 000 window), writes only the documents that differ or are missing,
 * and deletes documents whose saved search no longer exists. Before every write or delete the row
 * is read again, so a saved search purged meanwhile is never written back. Runs on a daemon thread
 * at a fixed delay; several nodes may run it, every step is idempotent.
 */
public class SavedSearchIndexReconciler implements SmartLifecycle {

  private static final System.Logger LOG =
      System.getLogger(SavedSearchIndexReconciler.class.getName());
  private static final int PAGE = 500;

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
    Map<SavedSearchId, String> stored = new HashMap<>();
    SavedSearchId after = null;
    while (true) {
      List<SavedSearchQueryIndex.Stored> page = index.listAfter(after, PAGE);
      for (SavedSearchQueryIndex.Stored s : page) {
        stored.put(s.id(), s.fingerprint());
      }
      if (page.size() < PAGE) {
        break;
      }
      after = page.get(page.size() - 1).id();
    }
    for (int offset = 0; ; offset += PAGE) {
      List<SavedSearch> page = searches.findPage(offset, PAGE);
      for (SavedSearch s : page) {
        SavedSearchQueryDocument doc = sync.documentOf(s);
        String have = stored.remove(s.id());
        if (doc.fingerprint().equals(have)) {
          continue;
        }
        // re-read: the row may have changed or been purged since the page was read
        searches.findById(s.id()).ifPresent(fresh -> index.upsert(sync.documentOf(fresh)));
      }
      if (page.size() < PAGE) {
        break;
      }
    }
    for (SavedSearchId orphan : stored.keySet()) {
      if (searches.findById(orphan).isEmpty()) {
        index.delete(orphan);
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
