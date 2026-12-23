package org.jobsite.notification.domain.model;

import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** A rendered message for the provider; the address is resolved and the content final. */
public record OutboundMessage(
    DeliveryId deliveryId,
    UserAccountId recipientId,
    TemplateKey templateKey,
    Channel channelHint,
    String address,
    Language language,
    String subject,
    String body,
    String senderId) {

  /** Contact data and content never appear in logs or exception texts. */
  @Override
  public String toString() {
    return "OutboundMessage[deliveryId=" + deliveryId + ", channel=" + channelHint + "]";
  }
}
