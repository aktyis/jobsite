package org.jobsite.notification.application.command;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ChannelRow;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DigestItem;
import org.jobsite.notification.domain.model.DispatchSummary;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.InAppNotificationId;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationPreferences;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.SmsOptIn;
import org.jobsite.notification.domain.model.TypePreference;
import org.jobsite.notification.domain.policy.ChannelSelection;
import org.jobsite.notification.domain.policy.ContactSourceRule;
import org.jobsite.notification.domain.policy.EmailFrequencyRule;
import org.jobsite.notification.domain.policy.NotificationCatalog;
import org.jobsite.notification.domain.policy.NotificationCatalog.Entry;
import org.jobsite.notification.domain.policy.RateLimitRule;
import org.jobsite.notification.domain.policy.RecipientResolution;

/**
 * UC1 DispatchNotification (package section 7): resolves the recipients of one event and writes the
 * in-app items, deliveries and digest items in the caller's transaction. No external call except
 * the read-only resolution ports.
 */
public final class NotificationDispatcher {

  private final CommandDependencies d;
  private final RecipientResolution resolution;
  private final RateLimitRule rateLimit;

  public NotificationDispatcher(CommandDependencies deps) {
    this.d = deps;
    this.resolution = new RecipientResolution(deps.employers(), deps.jobs());
    this.rateLimit = new RateLimitRule(deps.settings().maxPerUserPerDay());
  }

  /** Dispatches one type for one event. */
  public Result<DispatchSummary> dispatch(
      NotificationType type, EventFacts facts, UUID sourceEventId) {
    Entry entry = NotificationCatalog.of(type);
    Result<List<UserAccountId>> recipients = resolution.resolve(entry.audience(), facts);
    if (recipients.isFailure()) {
      return Result.failure(translate(recipients.error()));
    }
    Set<UserAccountId> distinct = new LinkedHashSet<>(recipients.value());
    DispatchSummary summary = DispatchSummary.NONE;
    for (UserAccountId recipient : distinct) {
      summary = summary.plus(dispatchTo(entry, recipient, facts, sourceEventId));
    }
    return Result.success(summary);
  }

  private static Error translate(Error error) {
    if (error.kind() == ErrorKind.UNAVAILABLE) {
      return NotificationErrors.lookupUnavailable();
    }
    return error;
  }

  private DispatchSummary dispatchTo(
      Entry entry, UserAccountId recipient, EventFacts facts, UUID sourceEventId) {
    boolean personal =
        entry.audience() == NotificationCatalog.Audience.SEEKER
            || entry.audience() == NotificationCatalog.Audience.USER;
    if (personal) {
      d.lock().lock(recipient);
      if (d.deletions().findById(JobSeekerId.forUserAccount(recipient)).isPresent()) {
        return new DispatchSummary(0, 0, 0, 1);
      }
    }
    NotificationType type = entry.type();
    ChannelRow row = d.policy().row(type);
    Optional<NotificationPreferences> prefs = d.preferences().find(recipient);
    Optional<TypePreference> stored = prefs.flatMap(p -> p.stored(type));
    SmsOptIn sms = prefs.map(NotificationPreferences::smsOptIn).orElse(new SmsOptIn(false, null));
    Set<Channel> channels = ChannelSelection.select(row, stored, sms);
    Map<String, String> params = paramsOf(facts);
    Instant now = d.clock().instant();
    int inApp = 0;
    int deliveries = 0;
    int digests = 0;
    if (channels.contains(Channel.IN_APP)) {
      InAppNotification item =
          InAppNotification.create(
              new InAppNotificationId(d.ids().newUuid()),
              recipient,
              type,
              entry.category(),
              params,
              entry.actionPath(),
              sourceEventId,
              now);
      if (d.inApp().insertIfAbsent(item)) {
        inApp++;
      }
    }
    if (channels.contains(Channel.EMAIL)) {
      EmailFrequency frequency =
          EmailFrequencyRule.frequency(
              type, row, stored, Optional.ofNullable(facts.payloadDelivery()));
      boolean immediate =
          frequency == EmailFrequency.IMMEDIATE
              && !rateLimit.overDailyLimit(row, sentToday(recipient, now));
      if (immediate) {
        if (insertDelivery(entry, recipient, Channel.EMAIL, params, sourceEventId, now)) {
          deliveries++;
        }
      } else if (insertDigest(type, recipient, params, sourceEventId, now)) {
        digests++;
      }
    }
    if (channels.contains(Channel.SMS)
        && insertDelivery(entry, recipient, Channel.SMS, params, sourceEventId, now)) {
      deliveries++;
    }
    return new DispatchSummary(inApp, deliveries, digests, 0);
  }

  /** Creates the delivery of one channel; a duplicate of the source event is ignored. */
  boolean insertDelivery(
      Entry entry,
      UserAccountId recipient,
      Channel channel,
      Map<String, String> params,
      UUID sourceEventId,
      Instant now) {
    Delivery delivery =
        Delivery.pending(
            new DeliveryId(d.ids().newUuid()),
            recipient,
            entry.type(),
            channel,
            entry.templateKey(),
            params,
            sourceEventId,
            ContactSourceRule.source(entry.type()),
            now);
    return d.deliveries().insertIfAbsent(delivery);
  }

  private boolean insertDigest(
      NotificationType type,
      UserAccountId recipient,
      Map<String, String> params,
      UUID sourceEventId,
      Instant now) {
    return d.digestItems()
        .insertIfAbsent(
            DigestItem.create(d.ids().newUuid(), recipient, type, params, sourceEventId, now));
  }

  private long sentToday(UserAccountId recipient, Instant now) {
    LocalDate day = now.atZone(ZoneOffset.UTC).toLocalDate();
    Instant start = day.atStartOfDay(ZoneOffset.UTC).toInstant();
    List<Delivery> today = new ArrayList<>(d.deliveries().findByRecipientSince(recipient, start));
    return today.stream()
        .filter(x -> x.sourceEventId() != null)
        .filter(x -> x.channel() == Channel.EMAIL || x.channel() == Channel.SMS)
        .filter(x -> !d.policy().row(x.type()).mandatory())
        .count();
  }

  private static Map<String, String> paramsOf(EventFacts facts) {
    Map<String, String> params = new HashMap<>(facts.params());
    if (facts.job() != null) {
      params.putIfAbsent("jobPostingId", facts.job().value().toString());
    }
    if (facts.applicationId() != null) {
      params.putIfAbsent("applicationId", facts.applicationId().toString());
    }
    return params;
  }
}
