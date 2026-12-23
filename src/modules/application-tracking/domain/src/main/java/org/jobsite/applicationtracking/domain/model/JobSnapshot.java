package org.jobsite.applicationtracking.domain.model;

import java.net.URI;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * What ApplyToJob needs of a job posting (BC-07 view mapped by the adapter). {@code status} is the
 * provider's text; only {@code "ACTIVE"} is open.
 */
public record JobSnapshot(
    JobPostingId id,
    String status,
    PostingSource source,
    EmployerId employerId,
    URI backlinkUrl,
    String title,
    Language titleLanguage) {

  public JobSnapshot {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(source, "source");
  }

  /** The status value of an open job. */
  public static final String ACTIVE = "ACTIVE";

  public boolean isActive() {
    return ACTIVE.equals(status);
  }
}
