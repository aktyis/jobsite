package org.jobsite.kernel.integration.support;

import java.util.function.ToIntFunction;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.kernel.integration.support.FixtureEvents.SubscriberReacted;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Fixture subscriber. Per invocation it: records the MessageContext under "handler:" + name + ":" +
 * eventId, counts the invocation, inserts a row into {@code <schema>.handled}, publishes {@code
 * SubscriberReacted} through its module's EventPublisher, then ends with the scripted {@link
 * Outcome}. The row and the outbox entry commit or roll back with the inbox transaction.
 */
final class ScriptedEventHandler<E extends IntegrationEvent> implements IntegrationEventHandler<E> {

  static final String REJECTED_CODE = "KERNEL_FIXTURE_REJECTED";
  static final String UNAVAILABLE_CODE = "KERNEL_FIXTURE_UNAVAILABLE";

  private final Class<E> type;
  private final String name;
  private final String schema;
  private final ToIntFunction<E> stepOf;
  private final JdbcClient jdbc;
  private final EventPublisher events;
  private final MessageContextHolder contexts;
  private final HandlerScript script;
  private final ContextProbe probe;

  ScriptedEventHandler(
      Class<E> type,
      String name,
      String schema,
      ToIntFunction<E> stepOf,
      JdbcClient jdbc,
      EventPublisher events,
      MessageContextHolder contexts,
      HandlerScript script,
      ContextProbe probe) {
    this.type = type;
    this.name = name;
    this.schema = schema;
    this.stepOf = stepOf;
    this.jdbc = jdbc;
    this.events = events;
    this.contexts = contexts;
    this.script = script;
    this.probe = probe;
  }

  @Override
  public Class<E> eventType() {
    return type;
  }

  @Override
  public String name() {
    return name;
  }

  @Override
  public Result<Void> handle(EventEnvelope<E> envelope) {
    E payload = envelope.payload();
    String aggregateId = payload.aggregateId();
    probe.context("handler:" + name + ":" + envelope.eventId(), contexts.current());
    script.invoked(name, aggregateId);
    jdbc.sql(
            "INSERT INTO "
                + schema
                + ".handled (event_id, handler_name, aggregate_id, step) VALUES (:e, :h, :a, :s)")
        .param("e", envelope.eventId())
        .param("h", name)
        .param("a", aggregateId)
        .param("s", stepOf.applyAsInt(payload))
        .update();
    events.publish(new SubscriberReacted(aggregateId, name));
    return switch (script.next(name, aggregateId)) {
      case SUCCEED -> Result.success();
      case UNAVAILABLE ->
          Result.failure(Error.unavailable(UNAVAILABLE_CODE, "Fixture dependency is down."));
      case REJECT -> Result.failure(Error.validation(REJECTED_CODE, "Fixture rejects this event."));
      case THROW -> throw new FixtureFailure("scripted failure in " + name);
    };
  }
}
