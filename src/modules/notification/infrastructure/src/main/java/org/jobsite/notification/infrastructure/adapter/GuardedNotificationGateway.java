package org.jobsite.notification.infrastructure.adapter;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.DeliveryReceipt;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.OutboundMessage;
import org.jobsite.notification.domain.port.NotificationGateway;

/**
 * Guard around the provider gateway: a hard timeout and no exception ever escapes. A timeout or an
 * exception is an UNAVAILABLE failure (the delivery is retried); the logs carry the delivery id and
 * the exception class only.
 */
public final class GuardedNotificationGateway implements NotificationGateway {

  private static final System.Logger LOG =
      System.getLogger(GuardedNotificationGateway.class.getName());

  private final NotificationGateway delegate;
  private final Duration timeout;
  private final ExecutorService executor =
      Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "notification-gateway");
        t.setDaemon(true);
        return t;
      });

  public GuardedNotificationGateway(NotificationGateway delegate, Duration timeout) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
    this.timeout = Objects.requireNonNull(timeout, "timeout");
  }

  @Override
  public Result<DeliveryReceipt> send(OutboundMessage message) {
    Future<Result<DeliveryReceipt>> call = executor.submit(() -> delegate.send(message));
    try {
      Result<DeliveryReceipt> result = call.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
      return result == null ? unavailable() : result;
    } catch (TimeoutException e) {
      call.cancel(true);
      LOG.log(System.Logger.Level.WARNING, "gateway timed out: deliveryId=" + message.deliveryId());
      return unavailable();
    } catch (ExecutionException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "gateway failed: deliveryId="
              + message.deliveryId()
              + " error="
              + e.getCause().getClass().getSimpleName());
      return unavailable();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return unavailable();
    }
  }

  private static Result<DeliveryReceipt> unavailable() {
    return Result.failure(
        Error.unavailable(
            NotificationErrors.GATEWAY_UNAVAILABLE, "the notification gateway is unavailable"));
  }
}
