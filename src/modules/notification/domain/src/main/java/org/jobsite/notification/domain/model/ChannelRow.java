package org.jobsite.notification.domain.model;

import java.util.Objects;

/** One row of the channel policy (package section 5.4). */
public record ChannelRow(
    NotificationType type,
    ChannelMode email,
    ChannelMode sms,
    ChannelMode inApp,
    EmailFrequency defaultEmailFrequency,
    boolean essential,
    boolean mandatory) {

  public ChannelRow {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(sms, "sms");
    Objects.requireNonNull(inApp, "inApp");
    Objects.requireNonNull(defaultEmailFrequency, "defaultEmailFrequency");
  }

  /** The mode of a channel. */
  public ChannelMode mode(Channel channel) {
    return switch (channel) {
      case EMAIL -> email;
      case SMS -> sms;
      case IN_APP -> inApp;
    };
  }

  /** Whether the policy ever uses the channel for the type. */
  public boolean allows(Channel channel) {
    return mode(channel) != ChannelMode.NOT_ALLOWED;
  }
}
