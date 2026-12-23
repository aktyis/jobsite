package org.jobsite.notification.domain.model;

import java.time.Instant;

/** The user's opt-in for non-essential SMS. */
public record SmsOptIn(boolean optedIn, Instant changedAt) {}
