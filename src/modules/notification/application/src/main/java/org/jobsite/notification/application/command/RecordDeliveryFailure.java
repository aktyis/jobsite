package org.jobsite.notification.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DeliveryStatus;

/**
 * Counts one failed attempt of a delivery whose send transaction rolled back (so a delivery that
 * keeps failing after the gateway call cannot be re-sent without limit).
 */
public record RecordDeliveryFailure(DeliveryId deliveryId) implements Command<DeliveryStatus> {}
