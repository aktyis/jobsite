package org.jobsite.jobdiscovery.domain.model;

/** Thrown by a repository when the owner already has a saved search with that name. */
public final class DuplicateSavedSearchNameException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public DuplicateSavedSearchNameException(SavedSearchId id) {
    super("saved search name already used (" + id + ")");
  }
}
