package org.jobsite.buildingblocks.contracts;

import java.util.Objects;

/** Reads {@link IntegrationEventType} metadata (Foundations §5.4, K-31). */
public final class IntegrationEvents {

  private IntegrationEvents() {}

  /**
   * The {@link IntegrationEventType} annotation of an event class.
   *
   * @throws IllegalArgumentException if the class is not annotated
   */
  public static IntegrationEventType typeOf(Class<? extends IntegrationEvent> eventClass) {
    Objects.requireNonNull(eventClass, "eventClass");
    IntegrationEventType type = eventClass.getAnnotation(IntegrationEventType.class);
    if (type == null) {
      throw new IllegalArgumentException(
          eventClass.getName()
              + " is not annotated @"
              + IntegrationEventType.class.getSimpleName());
    }
    return type;
  }
}
