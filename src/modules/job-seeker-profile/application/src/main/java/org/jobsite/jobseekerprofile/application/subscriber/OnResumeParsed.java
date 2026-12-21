package org.jobsite.jobseekerprofile.application.subscriber;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.ProfileSuggestion;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.port.ParsedResumeSource;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** #10: pending suggestions for the current resume (ResumeIntake step 3a, INV-04). */
public final class OnResumeParsed implements IntegrationEventHandler<ResumeParsed> {

  private final JobSeekerRepository seekers;
  private final ParsedResumeSource source;

  public OnResumeParsed(JobSeekerRepository seekers, ParsedResumeSource source) {
    this.seekers = seekers;
    this.source = source;
  }

  @Override
  public Class<ResumeParsed> eventType() {
    return ResumeParsed.class;
  }

  @Override
  public String name() {
    return "job-seeker-profile.ResumeParsedHandler";
  }

  @Override
  public Result<Void> handle(EventEnvelope<ResumeParsed> envelope) {
    ResumeParsed e = envelope.payload();
    ResumeId resumeId = new ResumeId(e.resumeId());
    Optional<JobSeeker> found = seekers.findByIdForUpdate(e.jobSeekerId());
    if (found.isEmpty() || !found.get().acceptsParseResultFor(resumeId)) {
      return Result.success();
    }
    Result<List<ExtractedField>> fields = source.findExtractedFields(e.parsedResumeId());
    if (fields.isFailure()) {
      Error err = fields.error();
      return Result.failure(
          err.kind() == ErrorKind.UNAVAILABLE ? err : Error.unavailable(err.code(), err.message()));
    }
    List<ProfileSuggestion> suggestions =
        fields.value().stream()
            .map(f ->
                new ProfileSuggestion(
                    f.fieldId(),
                    resumeId,
                    e.parsedResumeId(),
                    f.section(),
                    f.rawValue(),
                    f.normalizedValue(),
                    f.confidence(),
                    f.needsReview()))
            .toList();
    JobSeeker seeker = found.get();
    if (seeker.receiveSuggestions(resumeId, suggestions)) {
      seekers.save(seeker);
    }
    return Result.success();
  }
}
