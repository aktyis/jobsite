package org.jobsite.notification.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.DeliveryReceipt;
import org.jobsite.notification.domain.model.OutboundMessage;
import org.jobsite.notification.domain.model.ReceiptStatus;
import org.jobsite.notification.domain.port.NotificationGateway;

/**
 * Port fake for the external provider: records every message and answers per mode: DELIVERED
 * (default), SENT, UNAVAILABLE (for the next {@code n} calls or until healed) or REJECTED.
 */
public final class RecordingNotificationGateway implements NotificationGateway {

  private enum Mode {
    DELIVERED,
    SENT,
    UNAVAILABLE,
    REJECTED
  }

  private final List<OutboundMessage> sent = new ArrayList<>();
  private Mode mode = Mode.DELIVERED;
  private int unavailableCalls = Integer.MAX_VALUE;

  @Override
  public Result<DeliveryReceipt> send(OutboundMessage message) {
    sent.add(message);
    return switch (mode) {
      case DELIVERED ->
          Result.success(new DeliveryReceipt("prov-" + sent.size(), ReceiptStatus.DELIVERED));
      case SENT -> Result.success(new DeliveryReceipt("prov-" + sent.size(), ReceiptStatus.SENT));
      case UNAVAILABLE -> {
        if (--unavailableCalls <= 0) {
          mode = Mode.DELIVERED;
        }
        yield Result.failure(Error.unavailable(Codes.GATEWAY_UNAVAILABLE, "provider down (test)"));
      }
      case REJECTED ->
          Result.failure(Error.validation(Codes.ADDRESS_REJECTED, "address rejected (test)"));
    };
  }

  public void unavailableForever() {
    mode = Mode.UNAVAILABLE;
    unavailableCalls = Integer.MAX_VALUE;
  }

  /** UNAVAILABLE for the next {@code calls} sends, then DELIVERED again. */
  public void unavailableFor(int calls) {
    mode = Mode.UNAVAILABLE;
    unavailableCalls = calls;
  }

  public void rejecting() {
    mode = Mode.REJECTED;
  }

  public void receiptSent() {
    mode = Mode.SENT;
  }

  public void healthy() {
    mode = Mode.DELIVERED;
  }

  public List<OutboundMessage> messages() {
    return List.copyOf(sent);
  }

  public int calls() {
    return sent.size();
  }

  public OutboundMessage last() {
    return sent.get(sent.size() - 1);
  }
}
