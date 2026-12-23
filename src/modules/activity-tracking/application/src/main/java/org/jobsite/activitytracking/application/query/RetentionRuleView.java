package org.jobsite.activitytracking.application.query;

/** {@code retention} is an ISO-8601 duration, or {@code "BUSINESS_KEPT"}. */
public record RetentionRuleView(String activityType, String retention, boolean businessKept) {

  public static final String BUSINESS_KEPT = "BUSINESS_KEPT";
}
