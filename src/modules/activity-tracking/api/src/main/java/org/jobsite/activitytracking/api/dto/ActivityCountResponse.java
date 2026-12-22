package org.jobsite.activitytracking.api.dto;

import java.time.Instant;

/** Number of activities of one type in a period. */
public record ActivityCountResponse(String activityType, Instant from, Instant to, long count) {}
