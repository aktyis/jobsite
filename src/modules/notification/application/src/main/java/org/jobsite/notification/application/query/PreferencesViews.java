package org.jobsite.notification.application.query;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ChannelPolicy;
import org.jobsite.notification.domain.model.ChannelRow;
import org.jobsite.notification.domain.model.NotificationPreferences;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.PreferencesView;
import org.jobsite.notification.domain.model.SmsOptIn;
import org.jobsite.notification.domain.model.TypePreference;
import org.jobsite.notification.domain.model.TypePreferenceView;

/** The effective preferences of a user: stored choices over the policy defaults. */
public final class PreferencesViews {

  private static final UserAccountId NOBODY = new UserAccountId(new UUID(0, 1));

  private PreferencesViews() {}

  /** One row for every catalog type; no stored preferences means all defaults. */
  public static PreferencesView of(Optional<NotificationPreferences> stored, ChannelPolicy policy) {
    List<TypePreferenceView> types = new ArrayList<>();
    for (NotificationType type : NotificationType.values()) {
      ChannelRow row = policy.row(type);
      TypePreference effective =
          stored
              .map(p -> p.effective(type, row))
              .orElseGet(() -> NotificationPreferences.initial(NOBODY).effective(type, row));
      Set<Channel> allowed = EnumSet.noneOf(Channel.class);
      for (Channel c : Channel.values()) {
        if (row.allows(c)) {
          allowed.add(c);
        }
      }
      types.add(
          new TypePreferenceView(
              type,
              row.mandatory(),
              row.essential(),
              allowed,
              effective.emailEnabled(),
              effective.inAppEnabled(),
              effective.emailFrequency()));
    }
    boolean sms =
        stored.map(NotificationPreferences::smsOptIn).map(SmsOptIn::optedIn).orElse(false);
    return new PreferencesView(types, sms);
  }
}
