package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchQueryDocument;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Defers the percolator writes of a command to after the commit (package 11.2): a rolled-back
 * command leaves the index untouched, and a failing index never fails a committed command (the
 * reconciler repairs it). {@code deleteByOwner} is NOT deferred: the purge needs it inside its
 * transaction, before the acknowledgement (INV-BC12-12). Outside a transaction everything runs at
 * once.
 */
public final class AfterCommitSavedSearchQueryIndex implements SavedSearchQueryIndex {

  private static final System.Logger LOG =
      System.getLogger(AfterCommitSavedSearchQueryIndex.class.getName());

  private final SavedSearchQueryIndex delegate;
  private final SavedSearchRepository searches;

  /**
   * @param searches PostgreSQL, re-read before a deferred upsert: the saved search may have been
   *     deleted or purged between the commit and the write, and the document must not come back
   */
  public AfterCommitSavedSearchQueryIndex(
      SavedSearchQueryIndex delegate, SavedSearchRepository searches) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
    this.searches = Objects.requireNonNull(searches, "searches");
  }

  @Override
  public void upsert(SavedSearchQueryDocument doc) {
    afterCommit(
        "upsert",
        () -> {
          if (searches.findById(doc.savedSearchId()).isPresent()) {
            delegate.upsert(doc);
          }
        });
  }

  @Override
  public void delete(SavedSearchId id) {
    afterCommit("delete", () -> delegate.delete(id));
  }

  @Override
  public void deleteByOwnerAfterCommit(JobSeekerId owner) {
    afterCommit("sweep", () -> delegate.deleteByOwner(owner));
  }

  @Override
  public List<Stored> listAfter(SavedSearchId after, int limit) {
    return delegate.listAfter(after, limit);
  }

  @Override
  public int deleteByOwner(JobSeekerId owner) {
    return delegate.deleteByOwner(owner);
  }

  @Override
  public void setAlertsSuspendedByOwner(JobSeekerId owner, boolean suspended) {
    afterCommit("suspend", () -> delegate.setAlertsSuspendedByOwner(owner, suspended));
  }

  @Override
  public List<SavedSearchId> percolate(JobListingDocument listing) {
    return delegate.percolate(listing);
  }

  @Override
  public List<SavedSearchId> listIds(int offset, int limit) {
    return delegate.listIds(offset, limit);
  }

  private static void afterCommit(String op, Runnable write) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      write.run();
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            try {
              write.run();
            } catch (RuntimeException e) {
              LOG.log(
                  System.Logger.Level.WARNING,
                  "deferred percolator " + op + " failed: " + e.getClass().getSimpleName());
            }
          }
        });
  }
}
