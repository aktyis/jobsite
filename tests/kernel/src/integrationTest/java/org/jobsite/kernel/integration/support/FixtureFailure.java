package org.jobsite.kernel.integration.support;

/** The exception fixture handlers throw on purpose (a "bug" in Foundations §3.3 terms). */
public final class FixtureFailure extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public FixtureFailure(String message) {
    super(message);
  }
}
