package org.jobsite.notification.domain.model;

import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** The facts of one consumed event, as the dispatcher needs them (no foreign event types). */
public record EventFacts(
    Map<String, String> params,
    JobSeekerId seeker,
    EmployerId employer,
    JobPostingId job,
    UUID applicationId,
    UserAccountId user,
    String payloadDelivery) {

  public EventFacts {
    params = params == null ? Map.of() : Map.copyOf(params);
  }

  /** Facts addressed to a seeker. */
  public static EventFacts forSeeker(JobSeekerId seeker, Map<String, String> params) {
    return new EventFacts(params, seeker, null, null, null, null, null);
  }

  /** Facts addressed to the members of an employer. */
  public static EventFacts forEmployer(EmployerId employer, Map<String, String> params) {
    return new EventFacts(params, null, employer, null, null, null, null);
  }

  /** Facts addressed to the members of the employer that owns a job. */
  public static EventFacts forJobOwner(JobPostingId job, Map<String, String> params) {
    return new EventFacts(params, null, null, job, null, null, null);
  }

  /** Facts addressed to one user account. */
  public static EventFacts forUser(UserAccountId user, Map<String, String> params) {
    return new EventFacts(params, null, null, null, null, user, null);
  }
}
