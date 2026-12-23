package org.jobsite.jobdiscovery.domain.model;

import java.util.Objects;

/** Alert switch of a saved search: on/off and the delivery mode. */
public record AlertSetting(boolean enabled, AlertDelivery delivery) {

  public AlertSetting {
    Objects.requireNonNull(delivery, "delivery");
  }
}
