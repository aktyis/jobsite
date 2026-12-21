package org.jobsite.content.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/**
 * Identity of a help feedback row.
 *
 * @param value the UUID
 */
public record HelpFeedbackId(UUID value) implements TypedId {

  /** Rejects {@code null}. */
  public HelpFeedbackId {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
