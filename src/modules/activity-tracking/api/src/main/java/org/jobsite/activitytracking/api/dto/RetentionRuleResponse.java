package org.jobsite.activitytracking.api.dto;

/** {@code retention} is an ISO-8601 duration, or {@code BUSINESS_KEPT}. */
public record RetentionRuleResponse(String activityType, String retention, boolean businessKept) {}
