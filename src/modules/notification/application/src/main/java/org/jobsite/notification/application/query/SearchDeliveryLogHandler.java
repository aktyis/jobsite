package org.jobsite.notification.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryFilter;
import org.jobsite.notification.domain.model.DeliveryLogView;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.repository.DeliveryLogReadRepository;

/** US-71: the delivery log with masked addresses, newest first. */
public final class SearchDeliveryLogHandler
    implements QueryHandler<SearchDeliveryLog, Page<DeliveryLogView>> {

  private final DeliveryLogReadRepository log;

  public SearchDeliveryLogHandler(DeliveryLogReadRepository log) {
    this.log = Objects.requireNonNull(log, "log");
  }

  @Override
  public Class<SearchDeliveryLog> queryType() {
    return SearchDeliveryLog.class;
  }

  @Override
  public Result<Page<DeliveryLogView>> handle(SearchDeliveryLog query) {
    DeliveryFilter f = query.filter();
    if (f != null && f.from() != null && f.to() != null && f.from().isAfter(f.to())) {
      return Result.failure(NotificationErrors.invalidDateRange());
    }
    DeliveryFilter filter = f == null ? new DeliveryFilter(null, null, null, null, null, null) : f;
    List<DeliveryLogView> rows =
        log.search(filter, query.page(), query.size()).stream()
            .map(SearchDeliveryLogHandler::view)
            .toList();
    return Result.success(new Page<>(rows, query.page(), query.size(), log.count(filter)));
  }

  private static DeliveryLogView view(Delivery d) {
    return new DeliveryLogView(
        d.id().value(),
        d.recipientId().value(),
        d.maskedAddress(),
        d.type().name(),
        d.channel().name(),
        d.status().name(),
        d.attempts(),
        d.createdAt(),
        d.sentAt(),
        d.finalAt(),
        d.lastErrorCode());
  }
}
