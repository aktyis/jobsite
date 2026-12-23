package org.jobsite.notification.domain.model;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Entity;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * A user's stored preferences (id is the user account). A mandatory type cannot be switched off, a
 * channel that the policy does not allow cannot be switched on, a type without an entry has the
 * defaults of the policy.
 */
public final class NotificationPreferences extends Entity<UserAccountId> {

  private final Map<NotificationType, TypePreference> byType;
  private SmsOptIn smsOptIn;
  private final long version;

  private NotificationPreferences(
      UserAccountId user,
      Map<NotificationType, TypePreference> byType,
      SmsOptIn sms,
      long version) {
    super(user);
    this.byType = new EnumMap<>(NotificationType.class);
    this.byType.putAll(byType);
    this.smsOptIn = Objects.requireNonNull(sms, "smsOptIn");
    this.version = version;
  }

  /** Empty preferences of a user who never changed anything. */
  public static NotificationPreferences initial(UserAccountId user) {
    return new NotificationPreferences(user, Map.of(), new SmsOptIn(false, null), 0);
  }

  /** Rebuilds stored preferences (version 0 with no stored row inserts a new one). */
  public static NotificationPreferences restore(
      UserAccountId user,
      Map<NotificationType, TypePreference> byType,
      SmsOptIn sms,
      long version) {
    return new NotificationPreferences(user, byType, sms, version);
  }

  /**
   * Stores the preference of one type after checking it against the policy row (mandatory first,
   * then the channels the policy does not allow).
   */
  public Result<Void> change(NotificationType type, TypePreference preference, ChannelRow row) {
    Result<Void> valid = check(type, preference, row);
    if (valid.isFailure()) {
      return valid;
    }
    byType.put(type, preference);
    return Result.success();
  }

  /** The check of {@link #change} without storing. */
  public static Result<Void> check(
      NotificationType type, TypePreference preference, ChannelRow row) {
    if (row.mandatory()) {
      boolean emailOff = row.allows(Channel.EMAIL) && !preference.emailEnabled();
      boolean inAppOff = row.allows(Channel.IN_APP) && !preference.inAppEnabled();
      if (emailOff || inAppOff) {
        return Result.failure(NotificationErrors.mandatoryNotOptional(type));
      }
    }
    if (preference.emailEnabled() && !row.allows(Channel.EMAIL)) {
      return Result.failure(NotificationErrors.channelNotAllowed(type, Channel.EMAIL));
    }
    if (preference.inAppEnabled() && !row.allows(Channel.IN_APP)) {
      return Result.failure(NotificationErrors.channelNotAllowed(type, Channel.IN_APP));
    }
    return Result.success();
  }

  /** Switches the email of a type off, keeping the rest (the unsubscribe link). */
  public Result<Void> unsubscribeEmail(NotificationType type, ChannelRow row) {
    if (row.mandatory()) {
      return Result.failure(NotificationErrors.mandatoryNotOptional(type));
    }
    TypePreference current = effective(type, row);
    byType.put(type, new TypePreference(false, current.inAppEnabled(), current.emailFrequency()));
    return Result.success();
  }

  /** The effective values of a type: the stored choice or the policy defaults. */
  public TypePreference effective(NotificationType type, ChannelRow row) {
    TypePreference stored = byType.get(type);
    boolean email = row.allows(Channel.EMAIL);
    boolean inApp = row.allows(Channel.IN_APP);
    if (row.mandatory()) {
      return new TypePreference(
          email, inApp, stored == null ? row.defaultEmailFrequency() : stored.emailFrequency());
    }
    if (stored == null) {
      return new TypePreference(
          row.email() == ChannelMode.ALLOWED_ON,
          row.inApp() == ChannelMode.ALLOWED_ON,
          row.defaultEmailFrequency());
    }
    return new TypePreference(
        email && stored.emailEnabled(), inApp && stored.inAppEnabled(), stored.emailFrequency());
  }

  /** The stored choice of a type, if any. */
  public Optional<TypePreference> stored(NotificationType type) {
    return Optional.ofNullable(byType.get(type));
  }

  /** Opts in or out of non-essential SMS. */
  public void changeSmsOptIn(boolean optIn, Instant now) {
    this.smsOptIn = new SmsOptIn(optIn, now);
  }

  public UserAccountId userAccountId() {
    return id();
  }

  public Map<NotificationType, TypePreference> byType() {
    return Map.copyOf(byType);
  }

  public SmsOptIn smsOptIn() {
    return smsOptIn;
  }

  public long version() {
    return version;
  }
}
