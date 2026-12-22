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
import org.jobsite.jobposting.application.subscriber.EmployerDeactivatedSubscriber;
import org.jobsite.jobposting.application.subscriber.JobImportedFromPartnerSubscriber;
import org.jobsite.jobposting.application.subscriber.TaxonomyUpdatedSubscriber;

/** Composition of the BC-07 application layer (Foundations §5.6, seam TS-1). */
public final class JobPostingApplicationModule {

  public static final ModuleId ID = new ModuleId("job-posting");

  private JobPostingApplicationModule() {}

  public static HandlerSet handlers(JobPostingDependencies d) {
    return new HandlerSet(
        ID,
        Handlers.commands(d),
        new JobPostingQueries(d).handlers(),
        List.of(
            new JobImportedFromPartnerSubscriber(new PartnerImportService(d), d.importMetrics()),
            new EmployerDeactivatedSubscriber(d.postings(), d.pauseTasks(), d.clock()),
            new TaxonomyUpdatedSubscriber(d.postings(), d.flagTasks())));
  }

  /** The four {@code contracts.api} interfaces in one object (one Spring bean, K-47). */
  public static JobPostingFacade facade(CommandBus commands, QueryBus queries) {
    return new JobPostingFacade(commands, queries);
  }

  public static JobExpiryRunner expiryRunner(
      JobPostingDependencies d, CommandBus commands, QueryBus queries) {
    return new JobExpiryRunner(commands, d.postings(), d.settings(), d.clock(), d.ids());
  }

  public static EmployerPostingPauseWorker pauseWorker(
      JobPostingDependencies d, CommandBus commands, QueryBus queries) {
    return new EmployerPostingPauseWorker(commands, d.pauseTasks(), d.settings(), d.ids());
  }

  public static RetiredCodeFlagWorker retiredCodeFlagWorker(
      JobPostingDependencies d, CommandBus commands, QueryBus queries) {
    return new RetiredCodeFlagWorker(commands, d.flagTasks(), d.settings(), d.ids());
  }

  private static final class Handlers {
    private Handlers() {}

    static List<CommandHandler<?, ?>> commands(JobPostingDependencies d) {
      List<CommandHandler<?, ?>> out = new ArrayList<>();
      out.add(CommandHandlers.create(d));
      out.addAll(CommandHandlers.owner(d));
      out.addAll(CommandHandlers.system(d));
      return out;
    }
  }
}
