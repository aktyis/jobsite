package org.jobsite.applicationtracking.domain.model;

/** The unique pair (seeker, job) was violated by a concurrent insert (INV-BC13-01). */
public final class DuplicateApplicationException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public DuplicateApplicationException(Throwable cause) {
    super("an application of this seeker for this job already exists", cause);
  }
}
