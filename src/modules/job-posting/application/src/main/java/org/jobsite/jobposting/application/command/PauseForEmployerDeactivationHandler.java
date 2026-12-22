package org.jobsite.jobposting.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.application.JobPostingDependencies;
import org.jobsite.jobposting.domain.model.JobPosting;

/**
 * SAGA-DC-1 step: pauses one posting and marks its task DONE in one transaction. The task row is
 * locked first (SKIP LOCKED), so two workers never pause the same posting twice.
 */
final class PauseForEmployerDeactivationHandler
    implements CommandHandler<PauseForEmployerDeactivationCommand, Void> {

  static final String REASON_CODE = "EMPLOYER_DEACTIVATED";

  private final JobPostingDependencies d;

  PauseForEmployerDeactivationHandler(JobPostingDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<PauseForEmployerDeactivationCommand> commandType() {
    return PauseForEmployerDeactivationCommand.class;
  }

  @Override
  public Result<Void> handle(PauseForEmployerDeactivationCommand c) {
    if (!d.pauseTasks().lockPending(c.jobPostingId())) {
      return Result.success();
    }
    CommandTime time = CommandTime.of(d.clock(), d.settings());
    JobPosting posting = d.postings().findById(c.jobPostingId()).orElse(null);
    if (posting != null) {
      Result<Void> paused = posting.pauseBySystem(REASON_CODE, time.now());
      if (paused.isFailure()) {
        return paused;
      }
      Result<Void> saved = d.postings().save(posting);
      if (saved.isFailure()) {
        return saved;
      }
      DomainEvents.publish(d.events(), posting);
    }
    d.pauseTasks().markDone(c.jobPostingId(), time.now());
    return Result.success();
  }
}
