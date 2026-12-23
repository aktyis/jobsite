package org.jobsite.backoffice.domain.model;

import java.util.List;
import java.util.UUID;

/** The steps of one routed command, all sharing {@code correlationId}. */
public record CompositeAdminActionResult(UUID correlationId, List<AdminActionResult<?>> steps) {

  public CompositeAdminActionResult {
    steps = List.copyOf(steps);
  }
}
