package org.jobsite.jobdiscovery.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchQueryDocument;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.domain.service.JobSearchQueryBuilder;

/**
 * Best-effort percolator writes (Q-BC12-P08): PostgreSQL stays the source of truth, a failing index
 * never fails the command; the reconciler repairs differences. The infrastructure defers the real
 * write until after the commit.
 */
public final class PercolatorSync {

  private static final System.Logger LOG = System.getLogger(PercolatorSync.class.getName());

  private final SavedSearchQueryIndex index;
  private final JobSearchQueryBuilder queries;

  public PercolatorSync(SavedSearchQueryIndex index, JobSearchQueryBuilder queries) {
    this.index = Objects.requireNonNull(index, "index");
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  /** The percolator document of a saved search. */
  public SavedSearchQueryDocument documentOf(SavedSearch s) {
    return new SavedSearchQueryDocument(
        s.id(),
        s.ownerId(),
        s.alert().enabled(),
        s.alertsSuspended(),
        queries.alertQuery(s.criteria()));
  }

  public void upsert(SavedSearch s) {
    try {
      index.upsert(documentOf(s));
    } catch (RuntimeException e) {
      warn("upsert", s.id().toString(), e);
    }
  }

  public void delete(SavedSearchId id) {
    try {
      index.delete(id);
    } catch (RuntimeException e) {
      warn("delete", id.toString(), e);
    }
  }

  public void setSuspended(JobSeekerId owner, boolean suspended) {
    try {
      index.setAlertsSuspendedByOwner(owner, suspended);
    } catch (RuntimeException e) {
      warn("suspend", owner.toString(), e);
    }
  }

  private static void warn(String op, String id, RuntimeException e) {
    LOG.log(
        System.Logger.Level.WARNING,
        "percolator " + op + " failed for " + id + ": " + e.getClass().getSimpleName());
  }
}
