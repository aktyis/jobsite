package org.jobsite.backoffice.application.command;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminAuditEntryId;
import org.jobsite.backoffice.domain.model.AdminReportType;
import org.jobsite.backoffice.domain.model.AuditSource;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.backoffice.domain.model.GroupCount;
import org.jobsite.backoffice.domain.model.PostingGrouping;
import org.jobsite.backoffice.domain.model.ReportTable;
import org.jobsite.backoffice.domain.policy.AdminAccessPolicy;
import org.jobsite.backoffice.domain.policy.AdminArea;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Slice S8: builds one report from the owners' counts and audits the download (US-61). A report
 * with no data source yet is UNAVAILABLE (package 7); a failing source is an outage and is not
 * audited.
 */
public final class GenerateAdminReportHandler
    implements CommandHandler<GenerateAdminReport, ReportTable> {

  private static final int TOP_SEARCH_LIMIT = 50;
  private static final List<String> COLUMNS = List.of("label", "count");

  private final AdminCommandSupport support;

  public GenerateAdminReportHandler(AdminCommandSupport support) {
    this.support = support;
  }

  @Override
  public Class<GenerateAdminReport> commandType() {
    return GenerateAdminReport.class;
  }

  @Override
  public Result<ReportTable> handle(GenerateAdminReport c) {
    CommandDependencies d = support.deps();
    Result<Void> access = AdminAccessPolicy.check(c.actor(), AdminArea.ADMIN_ONLY);
    if (access.isFailure()) {
      return Result.failure(access.error());
    }
    if (c.type() == AdminReportType.POSTINGS_BY_SECTOR
        || c.type() == AdminReportType.POSTINGS_BY_INDUSTRY
        || c.type() == AdminReportType.SYSTEM_METRICS) {
      return Result.failure(BackOfficeErrors.reportNotAvailable());
    }
    if (c.from() == null || c.to() == null || !c.from().isBefore(c.to())) {
      return Result.failure(BackOfficeErrors.invalidDateRange());
    }
    Result<List<List<String>>> rows = rows(d, c.type(), c.from(), c.to());
    if (rows.isFailure()) {
      return Result.failure(rows.error());
    }
    var admin = AdminCommandSupport.adminOf(c.actor());
    AdminAuditEntry entry =
        AdminAuditEntry.record(
            new AdminAuditEntryId(d.ids().newUuid()),
            admin,
            AdminAction.DOWNLOAD_REPORT,
            AuditTargetType.REPORT,
            c.type().name(),
            null,
            null,
            null,
            ActionOutcome.ACCEPTED,
            null,
            AuditSource.ADMIN_COMMAND,
            d.ids().newUuid(),
            d.clock().instant());
    try {
      support.executor().persist(entry);
    } catch (RuntimeException e) {
      support.executor().failed(entry, entry.correlationId(), e);
      return Result.failure(BackOfficeErrors.auditFailed());
    }
    return Result.success(new ReportTable(COLUMNS, rows.value()));
  }

  private static Result<List<List<String>>> rows(
      CommandDependencies d, AdminReportType type, Instant from, Instant to) {
    return switch (type) {
      case POSTINGS_BY_GOVERNORATE -> grouped(d, PostingGrouping.GOVERNORATE, from, to);
      case POSTINGS_BY_REGION -> grouped(d, PostingGrouping.REGION, from, to);
      case POSTINGS_BY_OCCUPATION -> grouped(d, PostingGrouping.OCCUPATION, from, to);
      case POSTINGS_BY_CONTRACT_TYPE -> grouped(d, PostingGrouping.CONTRACT_TYPE, from, to);
      case POSTINGS_BY_SOURCE -> grouped(d, PostingGrouping.POSTING_SOURCE, from, to);
      case REGISTRATIONS -> counts(d, from, to, "SEEKER_REGISTERED", "EMPLOYER_REGISTERED");
      case JOB_INTERACTIONS -> counts(d, from, to, "JOB_VIEWED", "JOB_SAVED", "JOB_APPLIED");
      case TOP_SEARCHES -> {
        var searches = d.activityReports().topSearches(from, to, TOP_SEARCH_LIMIT);
        if (searches.isFailure()) {
          yield Result.failure(BackOfficeErrors.upstreamUnavailable());
        }
        List<List<String>> out = new ArrayList<>();
        searches.value().forEach(r -> out.add(List.of(r.query(), Long.toString(r.count()))));
        yield Result.success(out);
      }
      default -> Result.failure(BackOfficeErrors.reportNotAvailable());
    };
  }

  private static Result<List<List<String>>> grouped(
      CommandDependencies d, PostingGrouping by, Instant from, Instant to) {
    Result<List<GroupCount>> counts = d.postingStatistics().countPublished(by, from, to);
    if (counts.isFailure()) {
      return Result.failure(BackOfficeErrors.upstreamUnavailable());
    }
    List<List<String>> out = new ArrayList<>();
    counts.value().forEach(g -> out.add(List.of(g.code(), Long.toString(g.count()))));
    return Result.success(out);
  }

  private static Result<List<List<String>>> counts(
      CommandDependencies d, Instant from, Instant to, String... types) {
    List<List<String>> out = new ArrayList<>();
    for (String type : types) {
      Result<Long> count = d.activityReports().countByType(type, from, to);
      if (count.isFailure()) {
        return Result.failure(BackOfficeErrors.upstreamUnavailable());
      }
      out.add(List.of(type, Long.toString(count.value())));
    }
    return Result.success(out);
  }
}
