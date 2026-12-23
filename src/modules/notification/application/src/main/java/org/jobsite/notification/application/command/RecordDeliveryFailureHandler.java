package org.jobsite.notification.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.policy.DeliveryRetryPolicy;

/** Records a failed attempt (code PROCESSING_ERROR); the last attempt fails the delivery. */
public final class RecordDeliveryFailureHandler
    implements CommandHandler<RecordDeliveryFailure, DeliveryStatus> {

  private final CommandDependencies d;
  private final DeliveryRetryPolicy retry;

  public RecordDeliveryFailureHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.retry = new DeliveryRetryPolicy(deps.settings().retryMaxAttempts());
  }

  @Override
  public Class<RecordDeliveryFailure> commandType() {
    return RecordDeliveryFailure.class;
  }

  @Override
  public Result<DeliveryStatus> handle(RecordDeliveryFailure command) {
    Optional<Delivery> found = d.deliveries().findById(command.deliveryId());
    if (found.isEmpty()) {
      return Result.failure(NotificationErrors.notFound());
    }
    Delivery delivery = found.get();
    if (delivery.status() != DeliveryStatus.PENDING) {
      return Result.success(delivery.status());
    }
    Instant now = d.clock().instant();
    Optional<Instant> next = retry.nextAttempt(delivery.attempts() + 1, now);
    if (next.isPresent()) {
      delivery.retryLater(NotificationErrors.PROCESSING_ERROR, next.get(), null);
    } else {
      delivery.markFailed(NotificationErrors.PROCESSING_ERROR, now, null);
      d.events()
          .publish(SendDeliveryHandler.failedEvent(delivery, NotificationErrors.PROCESSING_ERROR));
    }
    d.deliveries().save(delivery);
    return Result.success(delivery.status());
  }
}
