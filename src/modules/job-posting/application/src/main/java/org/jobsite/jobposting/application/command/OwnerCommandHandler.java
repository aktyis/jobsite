package org.jobsite.jobposting.application.command;

import java.util.Objects;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.application.JobPostingDependencies;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.JobPostingErrors;
import org.jobsite.jobposting.domain.model.StatusActor;

/**
 * An owner command on one posting (package §14.1 steps 1-7): membership, load, ownership, the
 * aggregate method, save, events. One transaction, one aggregate.
 */
final class OwnerCommandHandler<C extends Command<Void>> implements CommandHandler<C, Void> {

  /** The aggregate call of one command. */
  @FunctionalInterface
  interface Action<C> {
    Result<Void> apply(JobPosting posting, C command, StatusActor actor, CommandTime time);
  }

  private final Class<C> type;
  private final Function<C, Actor> actor;
  private final Function<C, JobPostingId> id;
  private final Action<C> action;
  private final JobPostingDependencies d;

  OwnerCommandHandler(
      Class<C> type,
      Function<C, Actor> actor,
      Function<C, JobPostingId> id,
      Action<C> action,
      JobPostingDependencies deps) {
    this.type = Objects.requireNonNull(type, "type");
    this.actor = Objects.requireNonNull(actor, "actor");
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
    Actor who = actor.apply(command);
    Result<EmployerId> employer = OwnershipCheck.resolveEmployer(d.memberships(), who);
    if (employer.isFailure()) {
      return Result.failure(employer.error());
    }
    JobPosting posting = d.postings().findById(id.apply(command)).orElse(null);
    if (posting == null) {
      return Result.failure(JobPostingErrors.notFound());
    }
    if (!posting.isOwnedBy(employer.value())) {
      return Result.failure(JobPostingErrors.notOwner());
    }
    Result<Void> done =
        action.apply(
            posting,
            command,
            StatusActor.employer(who.userAccountId()),
            CommandTime.of(d.clock(), d.settings()));
    if (done.isFailure()) {
      return done;
    }
    return d.postings().save(posting).onSuccess(v -> DomainEvents.publish(d.events(), posting));
  }
}
