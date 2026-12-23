package org.jobsite.notification.api.dto;

/** One type of {@link UpdatePreferencesRequest}; {@code type} is the notification type name. */
public record TypePreferenceRequest(
    String type, Boolean emailEnabled, Boolean inAppEnabled, String emailFrequency) {}
