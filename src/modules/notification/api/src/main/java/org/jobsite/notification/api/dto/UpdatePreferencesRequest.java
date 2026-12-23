package org.jobsite.notification.api.dto;

import java.util.List;

/** PUT /notification-preferences/me. */
public record UpdatePreferencesRequest(List<TypePreferenceRequest> types) {}
