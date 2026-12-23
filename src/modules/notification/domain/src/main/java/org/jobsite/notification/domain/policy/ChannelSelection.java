package org.jobsite.notification.domain.policy;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ChannelMode;
import org.jobsite.notification.domain.model.ChannelRow;
import org.jobsite.notification.domain.model.SmsOptIn;
import org.jobsite.notification.domain.model.TypePreference;

/** Which channels a notification uses (INV-BC15-02 to INV-BC15-05). */
public final class ChannelSelection {

  private ChannelSelection() {}

  /**
   * Starts from the channels the row allows; the user's choice overrides the default of EMAIL and
   * IN_APP; a mandatory row ignores the choice; SMS only for an essential type or an opted-in user.
   */
  public static Set<Channel> select(
      ChannelRow row, Optional<TypePreference> preference, SmsOptIn smsOptIn) {
    Set<Channel> channels = EnumSet.noneOf(Channel.class);
    if (row.email() != ChannelMode.NOT_ALLOWED
        && (row.mandatory()
            || preference
                .map(TypePreference::emailEnabled)
                .orElse(row.email() == ChannelMode.ALLOWED_ON))) {
      channels.add(Channel.EMAIL);
    }
    if (row.inApp() != ChannelMode.NOT_ALLOWED
        && (row.mandatory()
            || preference
                .map(TypePreference::inAppEnabled)
                .orElse(row.inApp() == ChannelMode.ALLOWED_ON))) {
      channels.add(Channel.IN_APP);
    }
    if (row.sms() != ChannelMode.NOT_ALLOWED && (row.essential() || smsOptIn.optedIn())) {
      channels.add(Channel.SMS);
    }
    return channels;
  }
}
