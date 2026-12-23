package org.jobsite.notification.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.InAppNotificationView;
import org.jobsite.notification.domain.repository.InAppNotificationReadRepository;

/** US-69: the history, with the title in the requested language. */
public final class ListMyNotificationsHandler
    implements QueryHandler<ListMyNotifications, Page<InAppNotificationView>> {

  private final InAppNotificationReadRepository reads;
  private final InAppViews views;

  public ListMyNotificationsHandler(InAppNotificationReadRepository reads, InAppViews views) {
    this.reads = Objects.requireNonNull(reads, "reads");
    this.views = Objects.requireNonNull(views, "views");
  }

  @Override
  public Class<ListMyNotifications> queryType() {
    return ListMyNotifications.class;
  }

  @Override
  public Result<Page<InAppNotificationView>> handle(ListMyNotifications query) {
    UserAccountId user = query.actor().userAccountId();
    boolean unreadOnly = Boolean.TRUE.equals(query.unreadOnly());
    List<InAppNotificationView> items =
        reads.page(user, unreadOnly, query.page(), query.size()).stream()
            .map(i -> views.view(i, query.language()))
            .toList();
    return Result.success(
        new Page<>(items, query.page(), query.size(), reads.count(user, unreadOnly)));
  }
}
