package org.jobsite.notification.application.command;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.DeliveryId;

/** Turns the undigested items of one recipient into one digest delivery (UC1). */
public record SendDigest(UserAccountId recipient) implements Command<Optional<DeliveryId>> {}
