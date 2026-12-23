package org.jobsite.applicationtracking.api.dto;

import java.time.Instant;

/** One history entry; no user ids. */
public record StatusChangeResponse(
    String from, String to, String actorType, Instant at, String closureReason) {}
