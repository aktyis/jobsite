package org.jobsite.buildingblocks.application;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ActorType;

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

  /**
   * The context of a scheduled send that continues a journey (Q-BC01-P02): actor {@link
   * Actor#system()}.
   *
   * @param correlationId the journey's correlation id (required)
   * @param causationId the event that caused the work, or {@code null}
   */
  public static MessageContext system(UUID correlationId, UUID causationId) {
    return new MessageContext(correlationId, causationId, Actor.system());
  }

  /**
   * Checks the context of {@link CommandBus#send(Command, MessageContext)}: not {@code null}, actor
   * {@code SYSTEM}.
   *
   * @throws IllegalArgumentException if the actor is not {@code SYSTEM}
   */
  public static MessageContext requireSystem(MessageContext context) {
    Objects.requireNonNull(context, "context");
    if (context.actor().type() != ActorType.SYSTEM) {
      throw new IllegalArgumentException(
          "a send under a given MessageContext must use Actor.system(), was "
              + context.actor().type());
    }
    return context;
  }
}
