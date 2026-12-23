package org.jobsite.backoffice.application;

/** Stand-in with the simple name of Spring's exception, which this layer cannot import. */
final class OptimisticLockingFailureException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  OptimisticLockingFailureException() {
    super("conflict", null, false, false);
  }
}
