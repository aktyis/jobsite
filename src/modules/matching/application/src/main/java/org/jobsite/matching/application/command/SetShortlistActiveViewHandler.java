package org.jobsite.matching.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.Shortlist;

/** The shortlist of an archived job leaves the active view; a published job returns to it. */
public final class SetShortlistActiveViewHandler
    implements CommandHandler<SetShortlistActiveView, Void> {

  private final CommandDependencies d;

  public SetShortlistActiveViewHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<SetShortlistActiveView> commandType() {
    return SetShortlistActiveView.class;
  }

  @Override
  public Result<Void> handle(SetShortlistActiveView c) {
    Optional<JobMatchingView> job = d.jobViews().findById(c.id());
    Optional<Shortlist> shortlist = d.shortlists().findById(c.id());
    if (job.isEmpty() || shortlist.isEmpty()) {
      return Result.success();
    }
    boolean active = !job.get().archived();
    if (shortlist.get().activeView() != active) {
      shortlist.get().setActiveView(active);
      d.shortlists().save(shortlist.get());
    }
    return Result.success();
  }
}
