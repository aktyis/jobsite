package org.jobsite.jobposting.domain.service;

import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.domain.model.JobPosting;

/** Thin wrapper over {@link JobPosting#toCanonical()} (package §7). */
public final class CanonicalJobPostingMapper {
  public CanonicalJobPosting toCanonical(JobPosting posting) {
    return posting.toCanonical();
  }
}
