package org.jobsite.notification.domain.model;

/** The provider's answer for an accepted message. */
public record DeliveryReceipt(String providerMessageId, ReceiptStatus status) {}
