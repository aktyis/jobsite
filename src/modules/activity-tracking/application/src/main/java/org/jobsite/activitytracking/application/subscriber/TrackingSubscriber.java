package org.jobsite.activitytracking.application.subscriber;

import java.util.Objects;
import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Base of the activity subscribers (slice plan rule 4): translates the typed event into a {@link
 * SourceActivity} and hands it to {@link TrackActivityService} inside the inbox transaction. Every
 * dropped case is a {@code Success}; only an exception (retried by the inbox) leaves the handler.
 */
public abstract class TrackingSubscriber<E extends IntegrationEvent>
    implements IntegrationEventHandler<E> {

  public static final String PREFIX = "activity-tracking.";

  private final Class<E> eventType;
  private final String name;
  private final TrackActivityService service;

  protected TrackingSubscriber(
      Class<E> eventType, String handlerName, TrackActivityService service) {
    this.eventType = Objects.requireNonNull(eventType, "eventType");
    this.name = PREFIX + Objects.requireNonNull(handlerName, "handlerName");
    this.service = Objects.requireNonNull(service, "service");
  }

  /** The domain's view of the event. */
  protected abstract SourceActivity translate(E event);

  @Override
  public final Class<E> eventType() {
    return eventType;
  }

  @Override
  public final String name() {
    return name;
  }

  @Override
  public final Result<Void> handle(EventEnvelope<E> envelope) {
    Result<?> result =
        service.track(translate(envelope.payload()), envelope.eventId(), envelope.occurredAt());
    return result.isSuccess() ? Result.success() : Result.failure(result.error());
  }
}
