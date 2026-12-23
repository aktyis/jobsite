package org.jobsite.notification.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.repository.InAppNotificationReadRepository;

/** US-69 AC2: the badge number. */
public final class CountUnreadHandler implements QueryHandler<CountUnread, Long> {

  private final InAppNotificationReadRepository reads;

  public CountUnreadHandler(InAppNotificationReadRepository reads) {
    this.reads = Objects.requireNonNull(reads, "reads");
  }

  @Override
  public Class<CountUnread> queryType() {
    return CountUnread.class;
  }

  @Override
  public Result<Long> handle(CountUnread query) {
    return Result.success(reads.count(query.actor().userAccountId(), true));
  }
}
