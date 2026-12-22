package org.jobsite.activitytracking.api;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import org.jobsite.activitytracking.api.dto.ActivityCountResponse;
import org.jobsite.activitytracking.api.dto.PurgeRunResponse;
import org.jobsite.activitytracking.api.dto.RetentionRuleResponse;
import org.jobsite.activitytracking.api.dto.TopSearchResponse;
import org.jobsite.activitytracking.application.query.CountByTypeQuery;
import org.jobsite.activitytracking.application.query.GetPurgeRunsQuery;
import org.jobsite.activitytracking.application.query.GetRetentionPolicyQuery;
import org.jobsite.activitytracking.application.query.TopSearchesQuery;
import org.jobsite.activitytracking.domain.model.ActivityTrackingErrors;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * BC-10 REST API (package §12): four admin-only reads. Parameters are checked here so every bad
 * input answers with one of the module's 400 codes; the handlers check the limit again.
 */
@RestController
@RequestMapping("/api/v1/")
public class ActivityTrackingController {

  private static final String ADMIN = "hasRole('ADMIN')";

  private final QueryBus queries;

  public ActivityTrackingController(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @GetMapping("activity-purge-runs")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> purgeRuns(@RequestParam(defaultValue = "50") int limit) {
    return ResultResponses.ok(
        queries.ask(new GetPurgeRunsQuery(limit)),
        runs ->
            runs.stream()
                .map(r ->
                    new PurgeRunResponse(
                        r.runId(),
                        r.startedAt(),
                        r.finishedAt(),
                        r.status(),
                        r.deletedCounts(),
                        r.totalDeleted()))
                .toList());
  }

  @GetMapping("activity-retention-rules")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> retentionRules() {
    return ResultResponses.ok(
        queries.ask(new GetRetentionPolicyQuery()),
        rules ->
            rules.stream()
                .map(r ->
                    new RetentionRuleResponse(r.activityType(), r.retention(), r.businessKept()))
                .toList());
  }

  @GetMapping("activity-reports/counts")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> counts(
      @RequestParam String activityType, @RequestParam String from, @RequestParam String to) {
    ActivityType type = activityType(activityType);
    Instant start = instant(from);
    Instant end = instant(to);
    requirePeriod(start, end);
    return ResultResponses.ok(
        queries.ask(new CountByTypeQuery(type, start, end)),
        count -> new ActivityCountResponse(type.name(), start, end, count));
  }

  @GetMapping("activity-reports/top-searches")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> topSearches(
      @RequestParam String from,
      @RequestParam String to,
      @RequestParam(defaultValue = "10") int limit) {
    Instant start = instant(from);
    Instant end = instant(to);
    requirePeriod(start, end);
    if (limit < 1) {
      throw new ResultFailureException(
          ActivityTrackingErrors.invalidLimit(limit, 1, Integer.MAX_VALUE));
    }
    return ResultResponses.ok(
        queries.ask(new TopSearchesQuery(start, end, limit)),
        top ->
            top.stream().map(t -> new TopSearchResponse(t.normalizedQuery(), t.count())).toList());
  }

  private static ActivityType activityType(String name) {
    try {
      return ActivityType.valueOf(name);
    } catch (IllegalArgumentException e) {
      throw new ResultFailureException(ActivityTrackingErrors.unknownActivityType(name));
    }
  }

  private static Instant instant(String text) {
    try {
      return Instant.parse(text);
    } catch (DateTimeParseException e) {
      throw new ResultFailureException(invalidPeriod());
    }
  }

  private static void requirePeriod(Instant from, Instant to) {
    if (from.isAfter(to)) {
      throw new ResultFailureException(invalidPeriod());
    }
  }

  private static Error invalidPeriod() {
    return ActivityTrackingErrors.invalidPeriod();
  }
}
