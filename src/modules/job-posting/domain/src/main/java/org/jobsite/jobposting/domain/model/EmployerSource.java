package org.jobsite.jobposting.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

public record EmployerSource(EmployerId employerId) implements PostingSource {
  public EmployerSource {
    Objects.requireNonNull(employerId, "employerId");
  }

  @Override
  public SourceType type() {
    return SourceType.EMPLOYER;
  }
}
