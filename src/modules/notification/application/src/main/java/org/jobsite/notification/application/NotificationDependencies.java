package org.jobsite.notification.application;

import java.time.Clock;
import java.util.Objects;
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
import org.jobsite.notification.domain.repository.DeliveryLogReadRepository;
import org.jobsite.notification.domain.repository.DeliveryRepository;
import org.jobsite.notification.domain.repository.DigestItemRepository;
import org.jobsite.notification.domain.repository.InAppNotificationReadRepository;
import org.jobsite.notification.domain.repository.InAppNotificationRepository;
import org.jobsite.notification.domain.repository.NotificationPreferencesRepository;
import org.jobsite.notification.domain.repository.NotificationTemplateRepository;

/** Everything the BC-15 application layer needs from outside (Foundations section 5.6, TS-1). */
public record NotificationDependencies(
    NotificationTemplateRepository templates,
    NotificationPreferencesRepository preferences,
    InAppNotificationRepository inApp,
    DeliveryRepository deliveries,
    DigestItemRepository digestItems,
    DeletionConfirmationRepository deletionConfirmations,
    ChannelPolicy channelPolicy,
    ContactLookupPort contacts,
    EmployerRecipientsPort employerRecipients,
    JobInfoPort jobs,
    NotificationGateway gateway,
    UnsubscribeTokens unsubscribeTokens,
    Clock clock,
    IdGenerator ids,
    EventPublisher events,
    InAppNotificationReadRepository inAppReads,
    DeliveryLogReadRepository deliveryLog,
    RecipientLock recipientLock) {

  public NotificationDependencies {
    Objects.requireNonNull(templates, "templates");
    Objects.requireNonNull(preferences, "preferences");
    Objects.requireNonNull(inApp, "inApp");
    Objects.requireNonNull(deliveries, "deliveries");
    Objects.requireNonNull(digestItems, "digestItems");
    Objects.requireNonNull(deletionConfirmations, "deletionConfirmations");
    Objects.requireNonNull(channelPolicy, "channelPolicy");
    Objects.requireNonNull(contacts, "contacts");
    Objects.requireNonNull(employerRecipients, "employerRecipients");
    Objects.requireNonNull(jobs, "jobs");
    Objects.requireNonNull(gateway, "gateway");
    Objects.requireNonNull(unsubscribeTokens, "unsubscribeTokens");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
    Objects.requireNonNull(inAppReads, "inAppReads");
    Objects.requireNonNull(deliveryLog, "deliveryLog");
    Objects.requireNonNull(recipientLock, "recipientLock");
  }
}
