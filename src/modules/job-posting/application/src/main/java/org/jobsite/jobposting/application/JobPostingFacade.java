package org.jobsite.jobposting.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.application.command.ReinstateJobPostingCommand;
import org.jobsite.jobposting.application.command.RemoveJobPostingCommand;
import org.jobsite.jobposting.application.command.SuspendJobPostingCommand;
import org.jobsite.jobposting.application.query.AdminStatusHistoryQuery;
import org.jobsite.jobposting.application.query.CheckComplianceQuery;
import org.jobsite.jobposting.application.query.CountPublishedPostingsQuery;
import org.jobsite.jobposting.application.query.FindJobPostingViewQuery;
import org.jobsite.jobposting.application.query.FindJsonLdQuery;
import org.jobsite.jobposting.application.query.ListPostingsForAdminQuery;
import org.jobsite.jobposting.application.query.StandardSchemaQuery;
import org.jobsite.jobposting.contracts.api.ComplianceResultView;
import org.jobsite.jobposting.contracts.api.GroupCountView;
import org.jobsite.jobposting.contracts.api.JobPostingAdminReader;
import org.jobsite.jobposting.contracts.api.JobPostingAdminSummary;
import org.jobsite.jobposting.contracts.api.JobPostingModerationApi;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.api.StandardJobSchemaView;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobposting.domain.model.JobPostingStatus;

/**
 * The four {@code contracts.api} interfaces of BC-07 over the module's buses (K-47). An unexpected
 * failure of a reader query is an {@link IllegalStateException}; business failures of commands stay
 * {@link Result} failures.
 */
public final class JobPostingFacade
    implements JobPostingReader,
        JobPostingModerationApi,
        JobPostingAdminReader,
        JobPostingSchemaCompliance {

  static final int MAX_PAGE_SIZE = 100;

  private final CommandBus commands;
  private final QueryBus queries;

  JobPostingFacade(CommandBus commands, QueryBus queries) {
    this.commands = commands;
    this.queries = queries;
  }

  // ------------------------------------------------------------------ JobPostingReader

  @Override
  public Optional<JobPostingView> findById(JobPostingId id) {
    return ask(new FindJobPostingViewQuery(id));
  }

  @Override
  public Optional<String> findSchemaOrgJsonLd(JobPostingId id) {
    return ask(new FindJsonLdQuery(id));
  }

  // ------------------------------------------------------------------ JobPostingModerationApi

  @Override
  public Result<Void> suspend(
      JobPostingId id, AdminId adminId, JobSuspensionReason reasonCode, String note) {
    return commands.send(new SuspendJobPostingCommand(adminId, id, reasonCode, note));
  }

  @Override
  public Result<Void> reinstate(JobPostingId id, AdminId adminId) {
    return commands.send(new ReinstateJobPostingCommand(adminId, id));
  }

  @Override
  public Result<Void> remove(JobPostingId id, AdminId adminId, String reason) {
    return commands.send(new RemoveJobPostingCommand(adminId, id, reason));
  }

  // ------------------------------------------------------------------ JobPostingAdminReader

  @Override
  public Page<JobPostingAdminSummary> list(Set<String> statuses, int page, int size) {
    if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException("page must be >= 0 and size 1.." + MAX_PAGE_SIZE);
    }
    Set<JobPostingStatus> parsed = new java.util.LinkedHashSet<>();
    for (String s : statuses == null ? Set.<String>of() : statuses) {
      try {
        parsed.add(JobPostingStatus.valueOf(s));
      } catch (IllegalArgumentException | NullPointerException e) {
        throw new IllegalArgumentException("unknown job posting status", e);
      }
    }
    return ask(new ListPostingsForAdminQuery(parsed, page, size));
  }

  @Override
  public List<JobPostingStatusChangeView> statusHistory(JobPostingId id) {
    return ask(new AdminStatusHistoryQuery(id));
  }

  @Override
  public Result<List<GroupCountView>> countPublished(String grouping, Instant from, Instant to) {
    return queries.ask(new CountPublishedPostingsQuery(grouping, from, to));
  }

  // ------------------------------------------------------------------ JobPostingSchemaCompliance

  @Override
  public ComplianceResultView check(CanonicalJobPosting job) {
    return ask(new CheckComplianceQuery(job));
  }

  @Override
  public StandardJobSchemaView standardSchema() {
    return ask(new StandardSchemaQuery());
  }

  private <R> R ask(org.jobsite.buildingblocks.application.Query<R> query) {
    Result<R> r = queries.ask(query);
    if (r.isFailure()) {
      throw new IllegalStateException(
          "job-posting query " + query.getClass().getSimpleName() + " failed: " + r.error().code());
    }
    return r.value();
  }
}
