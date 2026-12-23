package org.jobsite.notification.infrastructure.adapter;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.DeliveryReceipt;
import org.jobsite.notification.domain.model.OutboundMessage;
import org.jobsite.notification.domain.model.ReceiptStatus;
import org.jobsite.notification.domain.port.NotificationGateway;

/**
 * The only gateway of Phase 1: it calls no provider. It accepts every message, reports it as
 * delivered and logs the delivery id and the channel; never the address, subject or body.
 */
public final class LoggingStubNotificationGateway implements NotificationGateway {

  private static final System.Logger LOG =
      System.getLogger(LoggingStubNotificationGateway.class.getName());

  @Override
  public Result<DeliveryReceipt> send(OutboundMessage message) {
    LOG.log(
        System.Logger.Level.INFO,
        "stub gateway accepted a message: deliveryId="
            + message.deliveryId()
            + " channel="
            + message.channelHint());
    return Result.success(
        new DeliveryReceipt("stub-" + message.deliveryId(), ReceiptStatus.DELIVERED));
  }
}
