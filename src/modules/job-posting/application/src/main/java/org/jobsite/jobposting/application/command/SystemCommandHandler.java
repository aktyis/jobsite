package org.jobsite.jobposting.application.command;

import java.util.Objects;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.application.JobPostingDependencies;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.JobPostingErrors;

/** A command that needs no ownership check: system (expiry) and admin moderation commands. */
final class SystemCommandHandler<C extends Command<Void>> implements CommandHandler<C, Void> {

  @FunctionalInterface
  interface Action<C> {
    Result<Void> apply(JobPosting posting, C command, CommandTime time);
  }

  private final Class<C> type;
  private final Function<C, JobPostingId> id;
  private final Action<C> action;
  private final JobPostingDependencies d;

  SystemCommandHandler(
      Class<C> type,
      Function<C, JobPostingId> id,
      Action<C> action,
      JobPostingDependencies deps) {
    this.type = Objects.requireNonNull(type, "type");
    this.id = Objects.requireNonNull(id, "id");
    this.action = Objects.requireNonNull(action, "action");
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<C> commandType() {
    return type;
  }

  @Override
  public Result<Void> handle(C command) {
    JobPosting posting = d.postings().findById(id.apply(command)).orElse(null);
    if (posting == null) {
      return Result.failure(JobPostingErrors.notFound());
    }
    Result<Void> done = action.apply(posting, command, CommandTime.of(d.clock(), d.settings()));
    if (done.isFailure()) {
      return done;
    }
    return d.postings().save(posting).onSuccess(v -> DomainEvents.publish(d.events(), posting));
  }
}
