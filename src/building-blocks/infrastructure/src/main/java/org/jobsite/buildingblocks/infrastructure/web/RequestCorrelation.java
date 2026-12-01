package org.jobsite.buildingblocks.infrastructure.web;

import java.util.Optional;
import java.util.UUID;

/**
 * The correlation id of the HTTP request handled by the current thread (Foundations §3.6, K-44).
 * Set by {@link CorrelationIdFilter}; read by the command and query buses and the problem mapping.
 */
public final class RequestCorrelation {

  /** Request and response header. */
  public static final String HEADER = "X-Correlation-Id";

  /** Request attribute holding the {@link UUID}. */
  public static final String ATTRIBUTE = RequestCorrelation.class.getName();

  private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

  private RequestCorrelation() {}

  /** The current request's correlation id, empty outside a request. */
  public static Optional<UUID> current() {
    return Optional.ofNullable(CURRENT.get());
  }

  static void set(UUID correlationId) {
    CURRENT.set(correlationId);
  }

  static void clear() {
    CURRENT.remove();
  }
}
