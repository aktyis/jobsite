package org.jobsite.notification.infrastructure.config;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.notification.domain.model.ChannelMode;
import org.jobsite.notification.domain.model.ChannelPolicy;
import org.jobsite.notification.domain.model.ChannelRow;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationType;
import org.springframework.beans.factory.config.YamlMapFactoryBean;
import org.springframework.core.io.Resource;

/**
 * Loads {@code notification/channel-policy.yml} and checks it (INV-BC15-02, INV-BC15-05): every
 * catalog type has exactly one row, no unknown type, SMS is allowed only for essential types.
 * Anything else stops the startup with {@code NOTIFICATION_CHANNEL_POLICY_INVALID}.
 */
public final class ChannelPolicyLoader {

  private ChannelPolicyLoader() {}

  public static ChannelPolicy load(Resource yaml) {
    Objects.requireNonNull(yaml, "yaml");
    Map<String, Object> root;
    try {
      YamlMapFactoryBean factory = new YamlMapFactoryBean();
      factory.setResources(yaml);
      factory.afterPropertiesSet();
      root = factory.getObject();
    } catch (RuntimeException e) {
      throw invalid("the file cannot be read: " + e.getClass().getSimpleName());
    }
    if (root == null) {
      throw invalid("the file is empty");
    }
    Map<NotificationType, ChannelRow> rows = new EnumMap<>(NotificationType.class);
    for (Map.Entry<String, Object> entry : root.entrySet()) {
      NotificationType type = type(entry.getKey());
      if (!(entry.getValue() instanceof Map<?, ?> row)) {
        throw invalid(type + " is not a row");
      }
      rows.put(type, row(type, row));
    }
    List<NotificationType> missing =
        java.util.Arrays.stream(NotificationType.values())
            .filter(t -> !rows.containsKey(t))
            .toList();
    if (!missing.isEmpty()) {
      throw invalid("rows are missing for " + missing);
    }
    return new ChannelPolicy(rows);
  }

  private static NotificationType type(String name) {
    try {
      return NotificationType.valueOf(name);
    } catch (IllegalArgumentException e) {
      throw invalid("unknown notification type " + name);
    }
  }

  private static ChannelRow row(NotificationType type, Map<?, ?> row) {
    ChannelMode email = mode(type, row, "email");
    ChannelMode sms = mode(type, row, "sms");
    ChannelMode inApp = mode(type, row, "inApp");
    EmailFrequency frequency =
        row.containsKey("defaultEmailFrequency")
            ? frequency(type, String.valueOf(row.get("defaultEmailFrequency")))
            : EmailFrequency.IMMEDIATE;
    boolean essential = bool(type, row, "essential", false);
    boolean mandatory = bool(type, row, "mandatory", false);
    if (sms != ChannelMode.NOT_ALLOWED && !essential) {
      throw invalid(type + " allows SMS but is not essential");
    }
    return new ChannelRow(type, email, sms, inApp, frequency, essential, mandatory);
  }

  private static ChannelMode mode(NotificationType type, Map<?, ?> row, String key) {
    Object value = row.get(key);
    if (value == null) {
      throw invalid(type + " has no " + key);
    }
    try {
      return ChannelMode.valueOf(String.valueOf(value));
    } catch (IllegalArgumentException e) {
      throw invalid(type + " has an unknown value for " + key);
    }
  }

  private static EmailFrequency frequency(NotificationType type, String value) {
    try {
      return EmailFrequency.valueOf(value);
    } catch (IllegalArgumentException e) {
      throw invalid(type + " has an unknown defaultEmailFrequency");
    }
  }

  private static boolean bool(NotificationType type, Map<?, ?> row, String key, boolean fallback) {
    Object value = row.get(key);
    if (value == null) {
      return fallback;
    }
    if (value instanceof Boolean b) {
      return b;
    }
    throw invalid(type + " has a non-boolean " + key);
  }

  private static IllegalStateException invalid(String detail) {
    return new IllegalStateException(NotificationErrors.CHANNEL_POLICY_INVALID + ": " + detail);
  }
}
