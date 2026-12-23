package org.jobsite.notification.application.process;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.application.command.NotificationSettings;
import org.jobsite.notification.application.command.RecordDeliveryFailure;
import org.jobsite.notification.application.command.SendDelivery;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.repository.DeliveryRepository;

/**
 * Claims the due deliveries (batch, lease, {@code FOR UPDATE SKIP LOCKED} in the store) and sends
 * each one in its own transaction. A failing delivery never stops the others; several nodes may run
 * it.
 */
public final class DeliveryWorker {

  private static final System.Logger LOG = System.getLogger(DeliveryWorker.class.getName());

  private final CommandBus commands;
  private final DeliveryRepository deliveries;
  private final Clock clock;
  private final IdGenerator ids;
  private final NotificationSettings settings;

  public DeliveryWorker(
      CommandBus commands,
      DeliveryRepository deliveries,
      Clock clock,
      IdGenerator ids,
      NotificationSettings settings) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.deliveries = Objects.requireNonNull(deliveries, "deliveries");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  /** One tick: a batch of due deliveries. */
  public void runOnce() {
    List<DeliveryId> due =
        deliveries.claimDue(clock.instant(), settings.lease(), settings.deliveryBatch());
    for (DeliveryId id : due) {
      try {
        Result<?> result =
            commands.send(new SendDelivery(id), MessageContext.system(ids.newUuid(), null));
        if (result.isFailure()) {
          LOG.log(
              System.Logger.Level.WARNING,
              "delivery not sent: deliveryId=" + id + " code=" + result.error().code());
        }
      } catch (RuntimeException e) {
        LOG.log(
            System.Logger.Level.WARNING,
            "delivery retried after the lease: deliveryId="
                + id
                + " error="
                + e.getClass().getSimpleName());
        recordFailure(id);
      }
    }
  }

  /** The send rolled back after a possible gateway call: count the attempt in a new transaction. */
  private void recordFailure(DeliveryId id) {
    try {
      commands.send(new RecordDeliveryFailure(id), MessageContext.system(ids.newUuid(), null));
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "delivery failure not recorded, the lease will expire: deliveryId=" + id);
    }
  }
}
