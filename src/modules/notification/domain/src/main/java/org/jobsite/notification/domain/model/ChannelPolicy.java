package org.jobsite.notification.domain.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** The channel policy: one row per catalog type. */
public record ChannelPolicy(Map<NotificationType, ChannelRow> rows) {

  public ChannelPolicy {
    Objects.requireNonNull(rows, "rows");
    EnumMap<NotificationType, ChannelRow> copy = new EnumMap<>(NotificationType.class);
    copy.putAll(rows);
    rows = Collections.unmodifiableMap(copy);
  }

  /** The row of a type. */
  public ChannelRow row(NotificationType type) {
    ChannelRow row = rows.get(type);
    if (row == null) {
      throw new IllegalArgumentException("no channel policy row for " + type);
    }
    return row;
  }
}
