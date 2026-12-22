package org.jobsite.jobposting.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.application.JobPostingDependencies;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.StatusActor;
import org.jobsite.jobposting.domain.service.JobPostingFactory;

/** Creates a DRAFT for the actor's employer; no event (package §10). */
final class CreateJobPostingHandler implements CommandHandler<CreateJobPostingCommand, JobPostingId> {

  private final JobPostingDependencies d;
  private final JobPostingFactory factory = new JobPostingFactory();

  CreateJobPostingHandler(JobPostingDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<CreateJobPostingCommand> commandType() {
    return CreateJobPostingCommand.class;
  }

  @Override
  public Result<JobPostingId> handle(CreateJobPostingCommand c) {
    Result<EmployerId> employer = OwnershipCheck.resolveEmployer(d.memberships(), c.actor());
    if (employer.isFailure()) {
      return Result.failure(employer.error());
    }
    Result<JobPosting> created =
        factory.createDraft(
            JobPostingId.newId(d.ids()),
            employer.value(),
            c.details(),
            StatusActor.employer(c.actor().userAccountId()),
            d.clock().instant(),
            d.taxonomy());
    if (created.isFailure()) {
      return Result.failure(created.error());
    }
    JobPosting posting = created.value();
    return d.postings().add(posting).map(v -> posting.id());
  }
}
