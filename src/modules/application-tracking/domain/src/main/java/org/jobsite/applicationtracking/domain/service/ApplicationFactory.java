package org.jobsite.applicationtracking.domain.service;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.JobSnapshot;
import org.jobsite.applicationtracking.domain.model.JobSummary;
import org.jobsite.applicationtracking.domain.model.ProfileSnapshotRef;
import org.jobsite.applicationtracking.domain.model.SeekerProfileSnapshot;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Builds a new application from the job and the confirmed profile (package section 7). */
public final class ApplicationFactory {

  public Application create(
      ApplicationId id,
      JobSeekerId seeker,
      UserAccountId by,
      JobSnapshot job,
      SeekerProfileSnapshot profile,
      String employerName,
      UUID snapshotId,
      Instant now) {
    Objects.requireNonNull(job, "job");
    Objects.requireNonNull(profile, "profile");
    return Application.submit(
        id,
        seeker,
        job.id(),
        job.employerId(),
        new ProfileSnapshotRef(snapshotId, profile.resumeDocumentId(), now),
        new JobSummary(job.title(), job.titleLanguage(), employerName),
        by,
        now);
  }
}
