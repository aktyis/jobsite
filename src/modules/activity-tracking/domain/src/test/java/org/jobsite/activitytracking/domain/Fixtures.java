package org.jobsite.activitytracking.domain;

import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

final class Fixtures {

  static final JobSeekerId SEEKER =
      new JobSeekerId(UUID.fromString("00000000-0000-4000-8000-000000000001"));
  static final EmployerId EMPLOYER =
      new EmployerId(UUID.fromString("00000000-0000-4000-8000-000000000002"));
  static final JobPostingId JOB =
      new JobPostingId(UUID.fromString("00000000-0000-4000-8000-000000000003"));

  private Fixtures() {}
}
