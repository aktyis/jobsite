package org.jobsite.applicationtracking.domain.policy;

import java.util.Objects;
import org.jobsite.applicationtracking.domain.model.Eligibility;
import org.jobsite.applicationtracking.domain.model.JobSnapshot;
import org.jobsite.applicationtracking.domain.model.PostingSource;

/** INV-BC13-02 and 03: which jobs take applications, which redirect, which are closed. */
public final class ApplicationEligibilityPolicy {

  /** Not ACTIVE is NotOpen (partner jobs too); an ACTIVE partner job redirects. */
  public Eligibility evaluate(JobSnapshot job) {
    Objects.requireNonNull(job, "job");
    if (!job.isActive()) {
      return new Eligibility.NotOpen();
    }
    if (job.source() == PostingSource.PARTNER) {
      return job.backlinkUrl() == null
          ? new Eligibility.NotOpen()
          : new Eligibility.RedirectToPartner(job.backlinkUrl());
    }
    return job.employerId() == null ? new Eligibility.NotOpen() : new Eligibility.Eligible();
  }
}
