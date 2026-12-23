package org.jobsite.jobdiscovery.api;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.application.command.RecordJobSearched;
import org.jobsite.jobdiscovery.application.command.RecordJobViewed;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.Viewer;

/**
 * Records the behaviour events #29 and #30 after a query has answered (K-42: a query handler cannot
 * publish). A failure is logged and never reaches the caller: the page is more important than its
 * statistics. Logs carry no keywords.
 */
public final class ActivityEmitter {

  private static final System.Logger LOG = System.getLogger(ActivityEmitter.class.getName());

  private final CommandBus commands;

  public ActivityEmitter(CommandBus commands) {
    this.commands = Objects.requireNonNull(commands, "commands");
  }

  /** Records one search with its total hit count. */
  public void searched(Viewer viewer, SearchCriteria criteria, long total) {
    send(new RecordJobSearched(viewer, criteria, (int) Math.min(total, Integer.MAX_VALUE)));
  }

  /** Records one opened job detail. */
  public void viewed(Viewer viewer, JobPostingId job) {
    send(new RecordJobViewed(viewer, job));
  }

  private void send(org.jobsite.buildingblocks.application.Command<Void> command) {
    try {
      Result<Void> r = commands.send(command);
      if (!r.isSuccess()) {
        LOG.log(System.Logger.Level.WARNING, "activity not recorded: " + r.error().code());
      }
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING, "activity not recorded: " + e.getClass().getSimpleName());
    }
  }
}
