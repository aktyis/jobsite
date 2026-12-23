package org.jobsite.notification.domain.model;

import java.time.Instant;
import java.util.UUID;

/** An in-app notification rendered for display. */
public record InAppNotificationView(
    UUID id,
    String type,
    String category,
    String title,
    String body,
    String actionPath,
    Instant createdAt,
    Instant readAt) {}
