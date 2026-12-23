package org.jobsite.activitytracking.domain.policy;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.activitytracking.domain.model.ActivityType;

/**
 * Retention of each activity type (INV-BC10-06): business types are kept, every other type has a
 * positive retention, from its override or the default. Building a policy with a gap fails.
 */
public record RetentionPolicy(Map<ActivityType, Duration> retention) {

  public static final Duration DEFAULT_RETENTION = Duration.ofDays(365);

  public RetentionPolicy {
    EnumMap<ActivityType, Duration> copy = new EnumMap<>(ActivityType.class);
    copy.putAll(retention);
    for (ActivityType type : ActivityType.values()) {
      Duration d = copy.get(type);
      if (type.business()) {
        if (d != null) {
          throw new IllegalArgumentException(type + " is a business type and has no retention");
        }
      } else if (d == null || d.isZero() || d.isNegative()) {
        throw new IllegalArgumentException("a positive retention is required for " + type);
      }
    }
    retention = Map.copyOf(copy);
  }

  /** 365 days for every non-business type. */
  public static RetentionPolicy defaults() {
    return of(DEFAULT_RETENTION, Map.of());
  }

  /**
   * The default retention for every non-business type, except those in {@code overrides}.
   *
   * @throws IllegalArgumentException for a missing default with a type left without retention, a
   *     non-positive duration, or an override of a business type
   */
  public static RetentionPolicy of(
      Duration defaultRetention, Map<ActivityType, Duration> overrides) {
    EnumMap<ActivityType, Duration> all = new EnumMap<>(ActivityType.class);
    for (ActivityType type : ActivityType.values()) {
      if (!type.business()) {
        all.put(type, defaultRetention);
      }
    }
    all.putAll(overrides);
    all.values().removeIf(java.util.Objects::isNull);
    return new RetentionPolicy(all);
  }

  /** The retention of the type; empty for business types. */
  public Optional<Duration> retentionOf(ActivityType type) {
    return Optional.ofNullable(retention.get(type));
  }

  public boolean isBusiness(ActivityType type) {
    return type.business();
  }
}
