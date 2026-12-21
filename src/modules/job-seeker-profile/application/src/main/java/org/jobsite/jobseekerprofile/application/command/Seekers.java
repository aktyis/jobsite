package org.jobsite.jobseekerprofile.application.command;

import java.util.function.Function;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Loads a seeker for a change (row-locked in the database, I08) and saves it on success. */
public final class Seekers {

  private final JobSeekerRepository repository;

  public Seekers(JobSeekerRepository repository) {
    this.repository = repository;
  }

  public JobSeekerRepository repository() {
    return repository;
  }

  /** Runs {@code change} on the locked seeker; saves when it succeeds. Unknown → _NOT_FOUND. */
  public <R> Result<R> change(JobSeekerId id, Function<JobSeeker, Result<R>> change) {
    return repository
        .findByIdForUpdate(id)
        .map(
            s -> {
              Result<R> r = change.apply(s);
              if (r.isSuccess()) {
                repository.save(s);
              }
              return r;
            })
        .orElseGet(() -> Result.failure(JobSeekerProfileErrors.notFound()));
  }
}
