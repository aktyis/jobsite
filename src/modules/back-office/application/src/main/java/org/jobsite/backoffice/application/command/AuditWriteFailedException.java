package org.jobsite.backoffice.application.command;

import java.util.UUID;

/** The audit entry or its event could not be written after the owner call (A46). */
public final class AuditWriteFailedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final UUID correlationId;

  public AuditWriteFailedException(UUID correlationId, Throwable cause) {
    super("audit write failed", cause);
    this.correlationId = correlationId;
  }

  public UUID correlationId() {
    return correlationId;
  }
}
