package org.jobsite.jobdiscovery.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** A logged-in job seeker: the only viewer who gets match percentages. */
public record SeekerViewer(JobSeekerId id) implements Viewer {

  public SeekerViewer {
    Objects.requireNonNull(id, "id");
  }
}
