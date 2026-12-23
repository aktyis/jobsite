package org.jobsite.notification.domain.model;

/** State of a delivery (package section 5.3). */
public enum DeliveryStatus {
  PENDING,
  SENT,
  DELIVERED,
  FAILED,
  SKIPPED
}
