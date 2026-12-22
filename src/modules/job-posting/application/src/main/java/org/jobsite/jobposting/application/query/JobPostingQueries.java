package org.jobsite.jobposting.application.query;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.jobposting.application.JobPostingDependencies;
import org.jobsite.jobposting.application.command.OwnershipCheck;
import org.jobsite.jobposting.contracts.api.ComplianceResultView;
import org.jobsite.jobposting.contracts.api.ComplianceViolationView;
import org.jobsite.jobposting.contracts.api.GroupCountView;
import org.jobsite.jobposting.contracts.api.JobPostingAdminSummary;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.api.StandardFieldView;
import org.jobsite.jobposting.contracts.api.StandardJobSchemaView;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.JobPostingErrors;
import org.jobsite.jobposting.domain.model.JobPostingPage;
import org.jobsite.jobposting.domain.model.JobPostingSearch;
import org.jobsite.jobposting.domain.model.SourceType;
import org.jobsite.jobposting.domain.policy.ComplianceContext;
import org.jobsite.jobposting.domain.policy.ComplianceResult;
import org.jobsite.jobposting.domain.policy.SchemaOrgCompliance;
import org.jobsite.jobposting.domain.policy.StandardJobSchema;

/** The BC-07 query side (package §10): all read models are built from the aggregate. */
public final class JobPostingQueries {

  static final int MAX_PAGE_SIZE = 100;
  private static final String UNSPECIFIED = "UNSPECIFIED";

  private final JobPostingDependencies d;
  private final SchemaOrgCompliance spec = new SchemaOrgCompliance();

  public JobPostingQueries(JobPostingDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  public List<QueryHandler<?, ?>> handlers() {
    List<QueryHandler<?, ?>> out = new ArrayList<>();
    out.add(of(GetJobPostingQuery.class, this::get));
    out.add(of(GetStatusHistoryQuery.class, this::history));
    out.add(of(ListJobPostingsQuery.class, this::list));
    out.add(of(FindJobPostingViewQuery.class, this::findView));
    out.add(of(FindJsonLdQuery.class, this::findJsonLd));
    out.add(of(ListPostingsForAdminQuery.class, this::listForAdmin));
    out.add(of(AdminStatusHistoryQuery.class, this::adminHistory));
    out.add(of(CountPublishedPostingsQuery.class, this::countPublished));
    out.add(pure(CheckComplianceQuery.class, this::check));
    out.add(pure(StandardSchemaQuery.class, q -> Result.success(standardSchema())));
    return out;
  }

  // ------------------------------------------------------------------ owner and admin

  private Result<JobPostingDetailsView> get(GetJobPostingQuery q) {
    return access(q.actor(), q.id()).map(Views::details);
  }

  private Result<List<StatusHistoryEntryView>> history(GetStatusHistoryQuery q) {
    boolean admin = q.actor().hasRole(Role.ADMIN);
    return access(q.actor(), q.id())
        .map(p -> p.statusHistory().stream().map(e -> Views.historyEntry(e, admin)).toList());
  }

  /** The posting if the actor may read it: an ADMIN, or a member of the owning employer. */
  private Result<JobPosting> access(Actor actor, org.jobsite.buildingblocks.sharedkernel.JobPostingId id) {
    boolean admin = actor.hasRole(Role.ADMIN);
    Result<EmployerId> employer =
        admin ? Result.success(null) : OwnershipCheck.resolveEmployer(d.memberships(), actor);
    if (employer.isFailure()) {
      return Result.failure(employer.error());
    }
    JobPosting posting = d.postings().findById(id).orElse(null);
    if (posting == null) {
      return Result.failure(JobPostingErrors.notFound());
    }
    if (!admin && !posting.isOwnedBy(employer.value())) {
      return Result.failure(JobPostingErrors.notOwner());
    }
    return Result.success(posting);
  }

  private Result<Page<JobPostingSummaryView>> list(ListJobPostingsQuery q) {
    if (q.page() < 0 || q.size() < 1 || q.size() > MAX_PAGE_SIZE) {
      return Result.failure(
          JobPostingErrors.validation("size", "page must be 0 or more and size 1 to 100"));
    }
    boolean admin = q.actor().hasRole(Role.ADMIN);
    EmployerId employerId = null;
    if (!admin) {
      Result<EmployerId> employer = OwnershipCheck.resolveEmployer(d.memberships(), q.actor());
      if (employer.isFailure()) {
        return Result.failure(employer.error());
      }
      if (q.source() == PostingSourceType.PARTNER) {
        return Result.success(Page.empty(q.page(), q.size()));
      }
      employerId = employer.value();
    }
    SourceType source = q.source() == null ? null : SourceType.valueOf(q.source().name());
    JobPostingPage page =
        d.postings().search(new JobPostingSearch(q.statuses(), source, employerId), q.page(), q.size());
    return Result.success(
        new Page<>(
            page.items().stream().map(Views::summary).toList(),
            q.page(),
            q.size(),
            page.totalItems()));
  }

  // ------------------------------------------------------------------ contracts.api readers

  private Result<Optional<JobPostingView>> findView(FindJobPostingViewQuery q) {
    return Result.success(d.postings().findById(q.id()).map(Views::view));
  }

  private Result<Optional<String>> findJsonLd(FindJsonLdQuery q) {
    return Result.success(
        d.postings()
            .findById(q.id())
            .filter(JobPosting::isSearchable)
            .map(p -> d.jsonLd().serialize(JsonLdDocument.of(p, d.employerNames()))));
  }

  private Result<Page<JobPostingAdminSummary>> listForAdmin(ListPostingsForAdminQuery q) {
    JobPostingPage page =
        d.postings().search(new JobPostingSearch(q.statuses(), null, null), q.page(), q.size());
    return Result.success(
        new Page<>(
            page.items().stream().map(Views::adminSummary).toList(),
            q.page(),
            q.size(),
            page.totalItems()));
  }

  private Result<List<JobPostingStatusChangeView>> adminHistory(AdminStatusHistoryQuery q) {
    return Result.success(
        d.postings()
            .findById(q.id())
            .map(p -> p.statusHistory().stream().map(Views::change).toList())
            .orElse(List.of()));
  }

  private Result<List<GroupCountView>> countPublished(CountPublishedPostingsQuery q) {
    Function<JobPosting, String> key = keyOf(q.grouping());
    if (key == null) {
      return Result.failure(JobPostingErrors.unsupportedGrouping());
    }
    if (q.from() == null || q.to() == null || !q.from().isBefore(q.to())) {
      return Result.failure(JobPostingErrors.validation("from", "must be before to"));
    }
    Map<String, Long> counts = new LinkedHashMap<>();
    for (JobPosting p : d.postings().findPublishedBetween(q.from(), q.to())) {
      counts.merge(key.apply(p), 1L, Long::sum);
    }
    return Result.success(
        counts.entrySet().stream()
            .map(e -> new GroupCountView(e.getKey(), e.getValue()))
            .sorted(
                Comparator.comparingLong(GroupCountView::count)
                    .reversed()
                    .thenComparing(GroupCountView::groupKey))
            .toList());
  }

  private Function<JobPosting, String> keyOf(String grouping) {
    if (grouping == null) {
      return null;
    }
    return switch (grouping) {
      case "GOVERNORATE" -> p -> governorate(p);
      case "REGION" ->
          p -> {
            String g = governorate(p);
            return UNSPECIFIED.equals(g) ? g : d.taxonomy().regionOf(g).orElse(UNSPECIFIED);
          };
      case "CONTRACT_TYPE" ->
          p -> p.content().contractType() == null ? UNSPECIFIED : p.content().contractType().name();
      case "OCCUPATION" -> p -> p.occupation() == null ? UNSPECIFIED : p.occupation().value();
      case "POSTING_SOURCE" -> p -> p.source().type().name();
      default -> null;
    };
  }

  private static String governorate(JobPosting p) {
    return p.content().workFormat().location() == null
        ? UNSPECIFIED
        : p.content().workFormat().location().governorateCode();
  }

  // ------------------------------------------------------------------ compliance

  private Result<ComplianceResultView> check(CheckComplianceQuery q) {
    ComplianceResult r = spec.check(q.job(), ComplianceContext.PARTNER_SOURCE);
    return Result.success(
        new ComplianceResultView(
            r.compliant(),
            r.violations().stream()
                .map(v -> new ComplianceViolationView(v.field(), v.rule(), v.message()))
                .toList()));
  }

  private static StandardJobSchemaView standardSchema() {
    return new StandardJobSchemaView(
        StandardJobSchema.fields().stream()
            .map(
                f ->
                    new StandardFieldView(
                        f.property(),
                        f.schemaOrgProperty(),
                        f.descriptionEn(),
                        f.descriptionAr(),
                        f.requiredForEmployer(),
                        f.requiredForPartner(),
                        f.validationRule()))
            .toList());
  }

  // ------------------------------------------------------------------ plumbing

  private static <Q extends Query<R>, R> QueryHandler<Q, R> of(
      Class<Q> type, Function<Q, Result<R>> f) {
    return new QueryHandler<>() {
      @Override
      public Class<Q> queryType() {
        return type;
      }

      @Override
      public Result<R> handle(Q query) {
        return f.apply(query);
      }
    };
  }

  private static <Q extends Query<R>, R> QueryHandler<Q, R> pure(
      Class<Q> type, Function<Q, Result<R>> f) {
    return new NonTransactionalQueryHandler<>() {
      @Override
      public Class<Q> queryType() {
        return type;
      }

      @Override
      public Result<R> handle(Q query) {
        return f.apply(query);
      }
    };
  }
}
