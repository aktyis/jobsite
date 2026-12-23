package org.jobsite.jobdiscovery.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** A logged-in user who is not a job seeker (employer, staff). */
public record OtherUserViewer(UserAccountId id) implements Viewer {

  public OtherUserViewer {
    Objects.requireNonNull(id, "id");
  }
}
