package org.jobsite.notification.domain.model;

import java.util.Set;

/** One row of the preferences page: the effective values of a type. */
public record TypePreferenceView(
    NotificationType type,
    boolean mandatory,
    boolean essential,
    Set<Channel> allowedChannels,
    boolean emailEnabled,
    boolean inAppEnabled,
    EmailFrequency emailFrequency) {}
