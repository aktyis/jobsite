package org.jobsite.jobposting.application.command;

import java.util.List;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.application.JobPostingDependencies;
import org.jobsite.jobposting.domain.model.JobPostingErrors;
import org.jobsite.jobposting.domain.policy.SchemaOrgCompliance;

/** The command handlers of BC-07, wired from the aggregate methods (package §10). */
public final class CommandHandlers {

  private CommandHandlers() {}

  public static CommandHandler<?, ?> create(JobPostingDependencies d) {
    return new CreateJobPostingHandler(d);
  }

  public static List<CommandHandler<?, ?>> owner(JobPostingDependencies d) {
    SchemaOrgCompliance spec = new SchemaOrgCompliance();
    return List.of(
        new OwnerCommandHandler<>(
            PublishJobPostingCommand.class,
            PublishJobPostingCommand::actor,
            PublishJobPostingCommand::id,
            (p, c, who, t) -> p.publish(who, t.now(), t.today(), spec, d.taxonomy()),
            d),
        new OwnerCommandHandler<>(
            EditJobPostingCommand.class,
            EditJobPostingCommand::actor,
            EditJobPostingCommand::id,
            (p, c, who, t) -> {
              if (p.version() != c.expectedVersion()) {
                return Result.failure(JobPostingErrors.concurrentModification());
              }
              return p.edit(c.details(), who, t.now(), spec, d.taxonomy()).map(changed -> null);
            },
            d),
        new OwnerCommandHandler<>(
            ExtendDeadlineCommand.class,
            ExtendDeadlineCommand::actor,
            ExtendDeadlineCommand::id,
            (p, c, who, t) -> p.extendDeadline(c.newDeadline(), who, t.now()),
            d),
        new OwnerCommandHandler<>(
            ChangeVisibilityCommand.class,
            ChangeVisibilityCommand::actor,
            ChangeVisibilityCommand::id,
            (p, c, who, t) -> p.changeVisibility(c.type(), c.audience(), who, t.now()),
            d),
        new OwnerCommandHandler<>(
            PauseJobPostingCommand.class,
            PauseJobPostingCommand::actor,
            PauseJobPostingCommand::id,
            (p, c, who, t) -> p.pause(who, t.now()),
            d),
        new OwnerCommandHandler<>(
            ResumeJobPostingCommand.class,
            ResumeJobPostingCommand::actor,
            ResumeJobPostingCommand::id,
            (p, c, who, t) -> p.resume(who, t.now(), t.today(), spec),
            d),
        new OwnerCommandHandler<>(
            ArchiveJobPostingCommand.class,
            ArchiveJobPostingCommand::actor,
            ArchiveJobPostingCommand::id,
            (p, c, who, t) -> p.archive(who, t.now()),
            d),
        new OwnerCommandHandler<>(
            RenewJobPostingCommand.class,
            RenewJobPostingCommand::actor,
            RenewJobPostingCommand::id,
            (p, c, who, t) ->
                p.renew(c.newDeadline(), c.autoClose(), who, t.now(), t.today(), spec, d.taxonomy()),
            d));
  }

  public static List<CommandHandler<?, ?>> system(JobPostingDependencies d) {
    return List.of(
        new SystemCommandHandler<>(
            ExpireJobPostingCommand.class,
            ExpireJobPostingCommand::id,
            (p, c, t) -> p.expire(t.now(), t.today()),
            d),
        new SystemCommandHandler<>(
            SuspendJobPostingCommand.class,
            SuspendJobPostingCommand::id,
            (p, c, t) ->
                p.suspend(
                    c.adminId(),
                    c.reasonCode() == null ? null : c.reasonCode().name(),
                    c.note(),
                    t.now()),
            d),
        new SystemCommandHandler<>(
            ReinstateJobPostingCommand.class,
            ReinstateJobPostingCommand::id,
            (p, c, t) -> p.reinstate(c.adminId(), t.now()),
            d),
        new SystemCommandHandler<>(
            RemoveJobPostingCommand.class,
            RemoveJobPostingCommand::id,
            (p, c, t) -> p.remove(c.adminId(), c.reason(), t.now()),
            d),
        new PauseForEmployerDeactivationHandler(d),
        new FlagRetiredCodesHandler(d));
  }
}
