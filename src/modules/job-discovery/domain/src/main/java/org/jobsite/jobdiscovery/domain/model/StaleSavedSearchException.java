package org.jobsite.jobdiscovery.domain.model;

/** Thrown by a repository when a saved search was changed by someone else (optimistic lock). */
public final class StaleSavedSearchException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public StaleSavedSearchException(SavedSearchId id) {
    super("saved search " + id + " was changed concurrently");
  }
}
