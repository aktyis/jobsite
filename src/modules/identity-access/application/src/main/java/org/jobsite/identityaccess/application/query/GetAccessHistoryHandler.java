package org.jobsite.identityaccess.application.query;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.Mappings;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccessLogFilter;
import org.jobsite.identityaccess.domain.repository.AccessLogRepository;

/** {@link GetAccessHistory}: LOGIN_SUCCEEDED, LOGIN_FAILED and ACCOUNT_LOCKED only. */
public final class GetAccessHistoryHandler
    implements QueryHandler<GetAccessHistory, List<AccessLogEntryView>> {

  static final Set<AccessEventType> TYPES =
      Set.of(
          AccessEventType.LOGIN_SUCCEEDED,
          AccessEventType.LOGIN_FAILED,
          AccessEventType.ACCOUNT_LOCKED);

  private final AccessLogRepository log;

  public GetAccessHistoryHandler(AccessLogRepository log) {
    this.log = Objects.requireNonNull(log, "log");
  }

  @Override
  public Class<GetAccessHistory> queryType() {
    return GetAccessHistory.class;
  }

  @Override
  public Result<List<AccessLogEntryView>> handle(GetAccessHistory query) {
    if (query.target() == null || query.limit() < 1) {
      return Result.success(List.of());
    }
    int size = Math.min(query.limit(), SearchAccessLogHandler.MAX_SIZE);
    return Result.success(
        SearchAccessLogHandler.search(
                log, new AccessLogFilter(query.target(), TYPES, null, null, null), 0, size)
            .items()
            .stream()
            .map(Mappings::toView)
            .toList());
  }
}
