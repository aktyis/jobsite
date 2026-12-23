package org.jobsite.notification.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.InAppNotificationView;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.repository.InAppNotificationRepository;

/** Renders one item for its recipient; another user's item is not found. */
public final class GetNotificationViewHandler
    implements QueryHandler<GetNotificationView, InAppNotificationView> {

  private final InAppNotificationRepository items;
  private final InAppViews views;

  public GetNotificationViewHandler(InAppNotificationRepository items, InAppViews views) {
    this.items = Objects.requireNonNull(items, "items");
    this.views = Objects.requireNonNull(views, "views");
  }

  @Override
  public Class<GetNotificationView> queryType() {
    return GetNotificationView.class;
  }

  @Override
  public Result<InAppNotificationView> handle(GetNotificationView query) {
    return items
        .findById(query.id())
        .filter(i -> i.recipientId().equals(query.recipient()) && i.deletedAt() == null)
        .map((InAppNotification i) -> Result.success(views.view(i, query.language())))
        .orElseGet(() -> Result.failure(NotificationErrors.notFound()));
  }
}
