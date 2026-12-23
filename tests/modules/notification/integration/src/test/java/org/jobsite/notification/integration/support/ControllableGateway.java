package org.jobsite.notification.integration.support;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DeliveryReceipt;
import org.jobsite.notification.domain.model.OutboundMessage;
import org.jobsite.notification.domain.model.ReceiptStatus;
import org.jobsite.notification.domain.port.NotificationGateway;

/**
 * The test {@code NotificationGateway} (slice plan rule 9: a forced-failure gateway is a test bean,
 * never a production property). Registered under the bean name {@code notificationGatewayDelegate}
 * by {@link UpstreamFakesConfiguration}; the module's {@code GuardedNotificationGateway} wraps it.
 * Thread-safe: the workers of I04 call it from two threads. Instance state, reset before every
 * test.
 */
public final class ControllableGateway implements NotificationGateway {

  private final List<OutboundMessage> sent = new CopyOnWriteArrayList<>();
  private final Map<DeliveryId, AtomicInteger> perDelivery = new ConcurrentHashMap<>();
  private volatile String failure;

  @Override
  public Result<DeliveryReceipt> send(OutboundMessage message) {
    sent.add(message);
    perDelivery.computeIfAbsent(message.deliveryId(), k -> new AtomicInteger()).incrementAndGet();
    String code = failure;
    if (code == null) {
      return Result.success(new DeliveryReceipt("it-" + sent.size(), ReceiptStatus.DELIVERED));
    }
    return code.equals("NOTIFICATION_ADDRESS_REJECTED")
        ? Result.failure(Error.validation(code, "rejected (test)"))
        : Result.failure(Error.unavailable(code, "down (test)"));
  }

  public void reset() {
    sent.clear();
    perDelivery.clear();
    failure = null;
  }

  /**
   * Every later send fails with the code (UNAVAILABLE, or a validation failure for
   * ADDRESS_REJECTED).
   */
  public void failWith(String code) {
    this.failure = code;
  }

  public void healthy() {
    this.failure = null;
  }

  public List<OutboundMessage> messages() {
    return List.copyOf(sent);
  }

  public int callsFor(DeliveryId id) {
    AtomicInteger n = perDelivery.get(id);
    return n == null ? 0 : n.get();
  }
}
