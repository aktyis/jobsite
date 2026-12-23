package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/** One entry of a setting's append-only history. */
public record SettingChange(
    String oldValue, String newValue, AdminId changedBy, String reason, Instant at) {

  public SettingChange {
    Objects.requireNonNull(oldValue, "oldValue");
    Objects.requireNonNull(newValue, "newValue");
    Objects.requireNonNull(changedBy, "changedBy");
    Objects.requireNonNull(at, "at");
  }
}
