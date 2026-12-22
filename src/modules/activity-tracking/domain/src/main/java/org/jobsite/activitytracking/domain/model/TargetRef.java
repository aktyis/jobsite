package org.jobsite.activitytracking.domain.model;

import java.util.Objects;

/** The thing an activity is about: a type and an id of at most 64 characters. */
public record TargetRef(TargetType type, String id) {

  public static final int MAX_ID_LENGTH = 64;

  public TargetRef {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(id, "id");
    if (id.isBlank() || id.length() > MAX_ID_LENGTH) {
      throw new IllegalArgumentException("target id must be 1 to " + MAX_ID_LENGTH + " characters");
    }
  }
}
