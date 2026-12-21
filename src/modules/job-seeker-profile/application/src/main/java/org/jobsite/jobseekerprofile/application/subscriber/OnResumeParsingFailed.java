package org.jobsite.jobseekerprofile.application.subscriber;

import java.util.Optional;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsingFailed;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** #11: marks the current resume as not parsed (US-10 AC4). */
public final class OnResumeParsingFailed implements IntegrationEventHandler<ResumeParsingFailed> {

  private final JobSeekerRepository seekers;

  public OnResumeParsingFailed(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<ResumeParsingFailed> eventType() {
    return ResumeParsingFailed.class;
  }

  @Override
  public String name() {
    return "job-seeker-profile.ResumeParsingFailedHandler";
  }

  @Override
  public Result<Void> handle(EventEnvelope<ResumeParsingFailed> envelope) {
    ResumeParsingFailed e = envelope.payload();
    Optional<JobSeeker> seeker = seekers.findByIdForUpdate(e.jobSeekerId());
    if (seeker.isPresent() && seeker.get().markParseFailed(new ResumeId(e.resumeId()))) {
      seekers.save(seeker.get());
    }
    return Result.success();
  }
}
