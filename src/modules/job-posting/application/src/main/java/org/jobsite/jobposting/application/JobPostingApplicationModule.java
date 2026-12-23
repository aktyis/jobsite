package org.jobsite.jobposting.application;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.jobposting.application.command.*;
import org.jobsite.jobposting.application.process.EmployerPostingPauseWorker;
import org.jobsite.jobposting.application.process.JobExpiryRunner;
import org.jobsite.jobposting.application.process.RetiredCodeFlagWorker;
import org.jobsite.jobposting.application.query.JobPostingQueries;
import org.jobsite.jobposting.application.query.QueryDependencies;
import org.jobsite.jobposting.application.subscriber.OnEmployerDeactivated;
import org.jobsite.jobposting.application.subscriber.OnJobImportedFromPartner;
import org.jobsite.jobposting.application.subscriber.OnTaxonomyUpdated;

/** Composition of the BC-07 application layer (Foundations §5.6, seam TS-1). */
public final class JobPostingApplicationModule {

  public static final ModuleId ID = new ModuleId("job-posting");

  private JobPostingApplicationModule() {}

  public static HandlerSet handlers(JobPostingDependencies d) {
    return new HandlerSet(
        ID,
        Handlers.commands(commandDeps(d)),
        new JobPostingQueries(queryDeps(d)).handlers(),
        List.of(
            new OnJobImportedFromPartner(
                new PartnerImportService(commandDeps(d)), d.importMetrics()),
            new OnEmployerDeactivated(d.postings(), d.pauseTasks(), d.clock()),
            new OnTaxonomyUpdated(d.postings(), d.flagTasks())));
  }

  /** The four {@code contracts.api} interfaces in one object (one Spring bean, K-47). */
  public static JobPostingFacade facade(CommandBus commands, QueryBus queries) {
    return new JobPostingFacade(commands, queries);
  }

  public static JobExpiryRunner expiryRunner(
      JobPostingDependencies d, CommandBus commands, QueryBus queries) {
    return new JobExpiryRunner(
        commands,
        d.postings(),
        d.settings().zone(),
        d.settings().expiryBatch(),
        d.clock(),
        d.ids());
  }

  public static EmployerPostingPauseWorker pauseWorker(
      JobPostingDependencies d, CommandBus commands, QueryBus queries) {
    return new EmployerPostingPauseWorker(
        commands, d.pauseTasks(), d.settings().pauseBatch(), d.ids());
  }

  public static RetiredCodeFlagWorker retiredCodeFlagWorker(
      JobPostingDependencies d, CommandBus commands, QueryBus queries) {
    return new RetiredCodeFlagWorker(
        commands, d.flagTasks(), d.settings().retiredCodeFlagBatch(), d.ids());
  }

  private static CommandDependencies commandDeps(JobPostingDependencies d) {
    return new CommandDependencies(
        d.postings(),
        d.pauseTasks(),
        d.flagTasks(),
        d.memberships(),
        d.taxonomy(),
        d.settings().zone(),
        d.clock(),
        d.ids(),
        d.events());
  }

  private static QueryDependencies queryDeps(JobPostingDependencies d) {
    return new QueryDependencies(
        d.postings(), d.memberships(), d.employerNames(), d.taxonomy(), d.jsonLd());
  }

  private static final class Handlers {
    private Handlers() {}

    static List<CommandHandler<?, ?>> commands(CommandDependencies d) {
      List<CommandHandler<?, ?>> out = new ArrayList<>();
      out.add(CommandHandlers.create(d));
      out.addAll(CommandHandlers.owner(d));
      out.addAll(CommandHandlers.system(d));
      return out;
    }
  }
}
