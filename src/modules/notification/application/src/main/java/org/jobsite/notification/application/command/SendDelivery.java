package org.jobsite.notification.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DeliveryStatus;

/** Sends one due delivery; the outcome is stored on the row (UC1). */
public record SendDelivery(DeliveryId deliveryId) implements Command<DeliveryStatus> {}
