package org.jobsite.buildingblocks.application;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/**
 * Correlation data of the message being handled (Foundations §5.5, K-44). Every envelope published
 * while handling inherits {@code correlationId} and {@code causationId}.
 *
 * @param correlationId one user journey: the request's {@code X-Correlation-Id}, a new UUID, or the
 *     incoming envelope's correlation id
 * @param causationId the incoming event id while handling an event; {@code null} for a top-level
 *     command
 * @param actor who performs the work ({@code SYSTEM} for event handlers)
 */
public record MessageContext(UUID correlationId, UUID causationId, Actor actor) {

  /** Requires correlation id and actor. */
  public MessageContext {
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(actor, "actor");
  }
}
