package org.jobsite.identityaccess.application.query;

import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.Mappings;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.domain.model.AccessLogEntry;
import org.jobsite.identityaccess.domain.model.AccessLogFilter;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.repository.AccessLogRepository;

/** {@link SearchAccessLog}: page ≥ 0, size 1..100, from before to ({@code INVALID_QUERY}). */
public final class SearchAccessLogHandler
    implements QueryHandler<SearchAccessLog, Page<AccessLogEntryView>> {

  /** Largest page size. */
  public static final int MAX_SIZE = 100;

  private final AccessLogRepository log;

  public SearchAccessLogHandler(AccessLogRepository log) {
    this.log = Objects.requireNonNull(log, "log");
  }

  @Override
  public Class<SearchAccessLog> queryType() {
    return SearchAccessLog.class;
  }

  @Override
  public Result<Page<AccessLogEntryView>> handle(SearchAccessLog q) {
    if (q.page() < 0) {
      return Result.failure(IdentityAccessErrors.invalidQuery("page must be >= 0"));
    }
    if (q.size() < 1 || q.size() > MAX_SIZE) {
      return Result.failure(IdentityAccessErrors.invalidQuery("size must be 1 to " + MAX_SIZE));
    }
    if (q.from() != null && q.to() != null && !q.from().isBefore(q.to())) {
      return Result.failure(IdentityAccessErrors.invalidQuery("from must be before to"));
    }
    AccessLogFilter filter =
        new AccessLogFilter(
            q.userAccountId(),
            q.eventType() == null ? Set.of() : Set.of(q.eventType()),
            q.from(),
            q.to(),
            q.sourceIp());
    Page<AccessLogEntry> page = search(log, filter, q.page(), q.size());
    return Result.success(
        new Page<>(
            page.items().stream().map(Mappings::toView).toList(),
            page.page(),
            page.size(),
            page.totalItems()));
  }

  /** The repository result as the kernel page it is (see {@link AccessLogRepository#search}). */
  @SuppressWarnings("unchecked") // every AccessLogRepository returns Page<AccessLogEntry>
  public static Page<AccessLogEntry> search(
      AccessLogRepository log, AccessLogFilter filter, int page, int size) {
    return (Page<AccessLogEntry>) log.search(filter, page, size);
  }
}
