package org.jobsite.notification.domain.model;

import java.util.Objects;

/** The user's choice for one notification type. */
public record TypePreference(
    boolean emailEnabled, boolean inAppEnabled, EmailFrequency emailFrequency) {

  public TypePreference {
    Objects.requireNonNull(emailFrequency, "emailFrequency");
  }
}
