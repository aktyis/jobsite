package org.jobsite.notification.application.command;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.notification.domain.model.ChannelMode;
import org.jobsite.notification.domain.model.ChannelPolicy;
import org.jobsite.notification.domain.model.ChannelRow;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.port.ContactLookupPort;
import org.jobsite.notification.domain.port.EmployerRecipientsPort;
import org.jobsite.notification.domain.port.JobInfoPort;
import org.jobsite.notification.domain.port.NotificationGateway;
import org.jobsite.notification.domain.port.RecipientLock;
import org.jobsite.notification.domain.port.UnsubscribeTokens;
import org.jobsite.notification.domain.repository.DeletionConfirmationRepository;
import org.jobsite.notification.domain.repository.DeliveryRepository;
import org.jobsite.notification.domain.repository.DigestItemRepository;
import org.jobsite.notification.domain.repository.InAppNotificationRepository;
import org.jobsite.notification.domain.repository.NotificationPreferencesRepository;
import org.jobsite.notification.domain.repository.NotificationTemplateRepository;

/** Mock-based {@link CommandDependencies}; every lookup answers "nothing" until stubbed. */
final class TestDeps {

  static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

  final NotificationTemplateRepository templates = mock(NotificationTemplateRepository.class);
  final NotificationPreferencesRepository preferences =
      mock(NotificationPreferencesRepository.class);
  final InAppNotificationRepository inApp = mock(InAppNotificationRepository.class);
  final DeliveryRepository deliveries = mock(DeliveryRepository.class);
  final DigestItemRepository digestItems = mock(DigestItemRepository.class);
  final DeletionConfirmationRepository deletions = mock(DeletionConfirmationRepository.class);
  final ContactLookupPort contacts = mock(ContactLookupPort.class);
  final EmployerRecipientsPort employers = mock(EmployerRecipientsPort.class);
  final JobInfoPort jobs = mock(JobInfoPort.class);
  final NotificationGateway gateway = mock(NotificationGateway.class);
  final UnsubscribeTokens tokens = mock(UnsubscribeTokens.class);
  final EventPublisher events = mock(EventPublisher.class);
  final RecipientLock lock = mock(RecipientLock.class);
  final NotificationSettings settings;
  final CommandDependencies deps;

  TestDeps() {
    this(NotificationSettings.DEFAULT, mandatoryNone());
  }

  TestDeps(NotificationSettings settings, ChannelPolicy policy) {
    this.settings = settings;
    IdGenerator ids = mock(IdGenerator.class);
    when(ids.newUuid()).thenAnswer(i -> UUID.randomUUID());
    when(deletions.findById(any())).thenReturn(Optional.empty());
    when(deletions.insertIfAbsent(any())).thenReturn(true);
    when(deliveries.insertIfAbsent(any())).thenReturn(true);
    when(inApp.insertIfAbsent(any())).thenReturn(true);
    when(digestItems.insertIfAbsent(any())).thenReturn(true);
    when(preferences.find(any())).thenReturn(Optional.empty());
    this.deps =
        new CommandDependencies(
            templates,
            preferences,
            inApp,
            deliveries,
            digestItems,
            deletions,
            policy,
            contacts,
            employers,
            jobs,
            gateway,
            tokens,
            Clock.fixed(NOW, ZoneOffset.UTC),
            ids,
            events,
            lock,
            settings);
  }

  /** Every type: e-mail and in-app on, SMS off, not mandatory, IMMEDIATE. */
  static ChannelPolicy mandatoryNone() {
    return policy(Map.of());
  }

  static ChannelPolicy policy(Map<NotificationType, ChannelRow> overrides) {
    Map<NotificationType, ChannelRow> rows = new EnumMap<>(NotificationType.class);
    for (NotificationType t : NotificationType.values()) {
      rows.put(
          t,
          new ChannelRow(
              t,
              ChannelMode.ALLOWED_ON,
              ChannelMode.NOT_ALLOWED,
              ChannelMode.ALLOWED_ON,
              EmailFrequency.IMMEDIATE,
              false,
              false));
    }
    rows.putAll(overrides);
    return new ChannelPolicy(rows);
  }
}
