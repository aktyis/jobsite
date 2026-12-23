package org.jobsite.notification.domain.model;

/** What a policy row says about one channel of one type. */
public enum ChannelMode {
  /** Allowed and on by default. */
  ALLOWED_ON,
  /** Allowed and off by default. */
  ALLOWED_OFF,
  /** Never used for the type. */
  NOT_ALLOWED
}
