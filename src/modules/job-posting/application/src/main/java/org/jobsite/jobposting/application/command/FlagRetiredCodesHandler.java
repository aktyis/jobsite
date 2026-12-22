package org.jobsite.jobposting.application.command;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.application.JobPostingDependencies;
import org.jobsite.jobposting.domain.model.CodeType;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.RetiredCodeFlag;
import org.jobsite.jobposting.domain.model.RetiredCodeFlagTask;

/** Flags the retired codes one posting still uses, then deletes the task (Q-BC07-P05). No event. */
final class FlagRetiredCodesHandler implements CommandHandler<FlagRetiredCodesCommand, Void> {

  private final JobPostingDependencies d;

  FlagRetiredCodesHandler(JobPostingDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<FlagRetiredCodesCommand> commandType() {
    return FlagRetiredCodesCommand.class;
  }

  @Override
  public Result<Void> handle(FlagRetiredCodesCommand c) {
    RetiredCodeFlagTask task = c.task();
    JobPosting posting = d.postings().findById(task.jobPostingId()).orElse(null);
    if (posting != null) {
      Set<RetiredCodeFlag> flags = new LinkedHashSet<>();
      posting
          .requiredSkills()
          .forEach(
              s -> {
                if (task.skillCodes().contains(s.code().value())) {
                  flags.add(
                      new RetiredCodeFlag(CodeType.SKILL, s.code().value(), task.taxonomyVersion()));
                }
              });
      if (posting.occupation() != null && task.occupationCodes().contains(posting.occupation().value())) {
        flags.add(
            new RetiredCodeFlag(
                CodeType.OCCUPATION, posting.occupation().value(), task.taxonomyVersion()));
      }
      if (posting.flagRetiredCodes(flags)) {
        Result<Void> saved = d.postings().save(posting);
        if (saved.isFailure()) {
          return saved;
        }
      }
    }
    d.flagTasks().delete(task.jobPostingId(), task.taxonomyVersion());
    return Result.success();
  }
}
