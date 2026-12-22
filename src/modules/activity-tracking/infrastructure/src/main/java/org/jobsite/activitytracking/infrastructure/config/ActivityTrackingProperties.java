package org.jobsite.activitytracking.infrastructure.config;

import java.time.Duration;
import java.util.Map;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.SignalType;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code jobsite.activity.*} (slice plan rule 12). {@code purge-cron = -} disables the purge and
 * {@code partition-cron = -} the partition maintenance (which also runs once at start-up,
 * independent of the purge); {@code retention} holds per-type ISO-8601 overrides, {@code
 * signal-weights} overrides of the default weights. The default retention is {@code
 * jobsite.retention.activity-days}.
 */
@ConfigurationProperties("jobsite.activity")
public record ActivityTrackingProperties(
    @DefaultValue("0 0 2 * * *") String purgeCron,
    @DefaultValue("0 0 1 * * *") String partitionCron,
    @DefaultValue("5000") int purgeBatchSize,
    @DefaultValue("2") int partitionsAhead,
    @DefaultValue Map<ActivityType, Duration> retention,
    @DefaultValue Map<SignalType, Double> signalWeights) {}
