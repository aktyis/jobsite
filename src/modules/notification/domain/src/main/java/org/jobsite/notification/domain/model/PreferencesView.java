package org.jobsite.notification.domain.model;

import java.util.List;

/** The effective preferences of a user. */
public record PreferencesView(List<TypePreferenceView> types, boolean smsOptIn) {}
