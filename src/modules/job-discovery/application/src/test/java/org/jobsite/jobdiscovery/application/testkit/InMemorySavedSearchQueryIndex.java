package org.jobsite.jobdiscovery.application.testkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchQueryDocument;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;

/**
 * In-memory percolator index: {@code percolate} returns the documents whose stored query matches
 * the listing ({@link SpecEvaluator}) and that have alerts enabled and not suspended. Records the
 * order of its calls ({@link #calls()}) and can be made to fail per operation.
 */
public final class InMemorySavedSearchQueryIndex implements SavedSearchQueryIndex, Snapshottable {

  private Map<SavedSearchId, SavedSearchQueryDocument> docs = new LinkedHashMap<>();
  private final List<String> calls = new ArrayList<>();
  private boolean failWrites;
  private boolean failDeleteByOwner;

  /** While true upsert, delete and setAlertsSuspendedByOwner throw. */
  public void failWrites(boolean value) {
    failWrites = value;
  }

  /** While true deleteByOwner throws. */
  public void failDeleteByOwner(boolean value) {
    failDeleteByOwner = value;
  }

  /** Puts a document in without a call record (a stale document that should not be there). */
  public void inject(SavedSearchQueryDocument doc) {
    docs.put(doc.savedSearchId(), doc);
  }

  public SavedSearchQueryDocument doc(SavedSearchId id) {
    return docs.get(id);
  }

  public int size() {
    return docs.size();
  }

  public List<SavedSearchQueryDocument> all() {
    return List.copyOf(docs.values());
  }

  /** Adds an entry to the call log (the harness notes published events here). */
  public void note(String entry) {
    calls.add(entry);
  }

  /** Call log like {@code "upsert"}, {@code "delete"}, {@code "deleteByOwner"}. */
  public List<String> calls() {
    return List.copyOf(calls);
  }

  @Override
  public void upsert(SavedSearchQueryDocument doc) {
    if (failWrites) {
      throw new IllegalStateException("percolator index is down (test)");
    }
    calls.add("upsert");
    docs.put(doc.savedSearchId(), doc);
  }

  @Override
  public void delete(SavedSearchId id) {
    if (failWrites) {
      throw new IllegalStateException("percolator index is down (test)");
    }
    calls.add("delete");
    docs.remove(id);
  }

  @Override
  public int deleteByOwner(JobSeekerId owner) {
    if (failDeleteByOwner) {
      throw new IllegalStateException("percolator index is down (test)");
    }
    calls.add("deleteByOwner");
    int before = docs.size();
    docs.values().removeIf(d -> d.ownerId().equals(owner));
    return before - docs.size();
  }

  @Override
  public void setAlertsSuspendedByOwner(JobSeekerId owner, boolean suspended) {
    if (failWrites) {
      throw new IllegalStateException("percolator index is down (test)");
    }
    calls.add("setAlertsSuspendedByOwner");
    for (SavedSearchQueryDocument d : List.copyOf(docs.values())) {
      if (d.ownerId().equals(owner)) {
        docs.put(
            d.savedSearchId(),
            new SavedSearchQueryDocument(
                d.savedSearchId(), d.ownerId(), d.alertEnabled(), suspended, d.query()));
      }
    }
  }

  @Override
  public List<SavedSearchId> percolate(JobListingDocument listing) {
    return docs.values().stream()
        .filter(d -> d.alertEnabled() && !d.alertsSuspended())
        .filter(d -> SpecEvaluator.matches(listing, d.query()))
        .map(SavedSearchQueryDocument::savedSearchId)
        .toList();
  }

  @Override
  public Object snapshot() {
    return new LinkedHashMap<>(docs);
  }

  @Override
  @SuppressWarnings("unchecked") // the snapshot is the map made by snapshot()
  public void restore(Object snapshot) {
    docs = new LinkedHashMap<>((Map<SavedSearchId, SavedSearchQueryDocument>) snapshot);
  }
}
