package org.jobsite.notification.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.ChannelPolicy;
import org.jobsite.notification.domain.model.PreferencesView;
import org.jobsite.notification.domain.repository.NotificationPreferencesRepository;

/** US-68: every type with its effective values. */
public final class GetNotificationPreferencesHandler
    implements QueryHandler<GetNotificationPreferences, PreferencesView> {

  private final NotificationPreferencesRepository preferences;
  private final ChannelPolicy policy;

  public GetNotificationPreferencesHandler(
      NotificationPreferencesRepository preferences, ChannelPolicy policy) {
    this.preferences = Objects.requireNonNull(preferences, "preferences");
    this.policy = Objects.requireNonNull(policy, "policy");
  }

  @Override
  public Class<GetNotificationPreferences> queryType() {
    return GetNotificationPreferences.class;
  }

  @Override
  public Result<PreferencesView> handle(GetNotificationPreferences query) {
    return Result.success(
        PreferencesViews.of(preferences.find(query.actor().userAccountId()), policy));
  }
}
