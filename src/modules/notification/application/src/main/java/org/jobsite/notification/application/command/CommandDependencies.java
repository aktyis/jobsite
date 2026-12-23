package org.jobsite.notification.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.notification.domain.model.ChannelPolicy;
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

/** What the write side of the module uses; built once by the module composition. */
public record CommandDependencies(
    NotificationTemplateRepository templates,
    NotificationPreferencesRepository preferences,
    InAppNotificationRepository inApp,
    DeliveryRepository deliveries,
    DigestItemRepository digestItems,
    DeletionConfirmationRepository deletions,
    ChannelPolicy policy,
    ContactLookupPort contacts,
    EmployerRecipientsPort employers,
    JobInfoPort jobs,
    NotificationGateway gateway,
    UnsubscribeTokens tokens,
    Clock clock,
    IdGenerator ids,
    EventPublisher events,
    RecipientLock lock,
    NotificationSettings settings) {}
