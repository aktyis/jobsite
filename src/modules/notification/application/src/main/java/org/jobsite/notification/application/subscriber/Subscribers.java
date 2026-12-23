package org.jobsite.notification.application.subscriber;

import java.util.HashMap;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Result;

/** Shared helpers of the BC-15 subscribers. */
final class Subscribers {

  static final String PREFIX = "notification.";
  static final int MAX_FREE_TEXT = 500;

  private Subscribers() {}

  /** The outcome of a dispatch without its value. */
  static Result<Void> outcome(Result<?> result) {
    return result.isSuccess() ? Result.success() : Result.failure(result.error());
  }

  /** Free text typed by an officer is cut to 500 characters (Q-BC15-P05). */
  static String cut(String text) {
    if (text == null) {
      return "";
    }
    return text.length() > MAX_FREE_TEXT ? text.substring(0, MAX_FREE_TEXT) : text;
  }

  static Map<String, String> params(String... keyValues) {
    Map<String, String> m = new HashMap<>();
    for (int i = 0; i < keyValues.length; i += 2) {
      m.put(keyValues[i], keyValues[i + 1]);
    }
    return m;
  }
}
