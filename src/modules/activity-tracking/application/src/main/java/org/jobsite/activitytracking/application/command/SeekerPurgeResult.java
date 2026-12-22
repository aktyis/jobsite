package org.jobsite.activitytracking.application.command;

import java.time.Instant;

/** What a seeker purge did. */
public record SeekerPurgeResult(int deleted, int anonymized, Instant purgedAt) {}
