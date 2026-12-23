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
        .map(s -> {
          Result<R> r = change.apply(s);
          if (r.isSuccess()) {
            repository.save(s);
          }
          return r;
        })
        .orElseGet(() -> Result.failure(JobSeekerProfileErrors.notFound()));
  }

  /**
   * Like {@link #change}, but saves only when {@code change} answers {@code true}: a no-op leaves
   * the row, its version and the child rows untouched (code review N5, Saga F-2).
   */
  public Result<Boolean> changeIfChanged(
      JobSeekerId id, Function<JobSeeker, Result<Boolean>> change) {
    return repository
        .findByIdForUpdate(id)
        .map(s -> {
          Result<Boolean> r = change.apply(s);
          if (r.isSuccess() && Boolean.TRUE.equals(r.value())) {
            repository.save(s);
          }
          return r;
        })
        .orElseGet(() -> Result.failure(JobSeekerProfileErrors.notFound()));
  }
}
