package org.jobsite.notification.infrastructure.config;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.notification.application.InAppNotificationHub;
import org.jobsite.notification.application.NotificationApplicationModule;
import org.jobsite.notification.application.NotificationDependencies;
import org.jobsite.notification.application.command.NotificationSettings;
import org.jobsite.notification.application.process.DeletionSnapshotSweeper;
import org.jobsite.notification.application.process.DeliveryWorker;
import org.jobsite.notification.application.process.DigestScheduler;
import org.jobsite.notification.domain.model.ChannelPolicy;
import org.jobsite.notification.domain.port.ContactLookupPort;
import org.jobsite.notification.domain.port.EmployerRecipientsPort;
import org.jobsite.notification.domain.port.JobInfoPort;
import org.jobsite.notification.domain.port.NotificationGateway;
import org.jobsite.notification.domain.port.RecipientLock;
import org.jobsite.notification.domain.port.UnsubscribeTokens;
import org.jobsite.notification.domain.repository.DeletionConfirmationRepository;
import org.jobsite.notification.domain.repository.DigestItemRepository;
import org.jobsite.notification.domain.repository.NotificationPreferencesRepository;
import org.jobsite.notification.domain.repository.NotificationTemplateRepository;
import org.jobsite.notification.infrastructure.adapter.ContactLookupAdapter;
import org.jobsite.notification.infrastructure.adapter.EmployerRecipientsAdapter;
import org.jobsite.notification.infrastructure.adapter.GuardedNotificationGateway;
import org.jobsite.notification.infrastructure.adapter.HmacUnsubscribeTokens;
import org.jobsite.notification.infrastructure.adapter.JobInfoAdapter;
import org.jobsite.notification.infrastructure.adapter.LoggingStubNotificationGateway;
import org.jobsite.notification.infrastructure.messaging.NotificationScheduler;
import org.jobsite.notification.infrastructure.persistence.JdbcDeletionConfirmationRepository;
import org.jobsite.notification.infrastructure.persistence.JdbcDeliveryRepository;
import org.jobsite.notification.infrastructure.persistence.JdbcDigestItemRepository;
import org.jobsite.notification.infrastructure.persistence.JdbcInAppNotificationRepository;
import org.jobsite.notification.infrastructure.persistence.JdbcNotificationPreferencesRepository;
import org.jobsite.notification.infrastructure.persistence.JdbcNotificationTemplateRepository;
import org.jobsite.notification.infrastructure.persistence.JdbcRecipientLock;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Spring wiring of BC-15: module descriptor (Flyway schema notification), JDBC repositories,
 * adapters onto BC-01, BC-05 and BC-07 (resolved at call time), the guarded stub gateway, the
 * channel policy, the handler set, the three processes and their schedulers. No bean calls a bus or
 * a provider in its constructor.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(NotificationProperties.class)
@Import({ContactLookupAdapter.class, EmployerRecipientsAdapter.class, JobInfoAdapter.class})
public class NotificationModuleConfiguration {

  /** Name of the optional test or provider gateway that the guard wraps. */
  public static final String GATEWAY_DELEGATE = "notificationGatewayDelegate";

  @Bean
  ModuleDescriptor notificationModule() {
    return ModuleDescriptor.of(NotificationModule.ID);
  }

  // ------------------------------------------------------------------ persistence

  @Bean
  NotificationTemplateRepository notificationTemplateRepository(JdbcClient jdbc) {
    return new JdbcNotificationTemplateRepository(jdbc);
  }

  @Bean
  NotificationPreferencesRepository notificationPreferencesRepository(JdbcClient jdbc) {
    return new JdbcNotificationPreferencesRepository(jdbc);
  }

  @Bean
  InAppNotificationHub notificationInAppHub() {
    return new InAppNotificationHub();
  }

  @Bean
  JdbcInAppNotificationRepository notificationInAppStore(
      JdbcClient jdbc, InAppNotificationHub hub) {
    return new JdbcInAppNotificationRepository(jdbc, hub);
  }

  @Bean
  JdbcDeliveryRepository notificationDeliveryStore(JdbcClient jdbc) {
    return new JdbcDeliveryRepository(jdbc);
  }

  @Bean
  DigestItemRepository notificationDigestItemRepository(JdbcClient jdbc) {
    return new JdbcDigestItemRepository(jdbc);
  }

  @Bean
  DeletionConfirmationRepository notificationDeletionConfirmationRepository(JdbcClient jdbc) {
    return new JdbcDeletionConfirmationRepository(jdbc);
  }

  @Bean
  RecipientLock notificationRecipientLock(JdbcClient jdbc) {
    return new JdbcRecipientLock(jdbc);
  }

  // ------------------------------------------------------------------ policy, tokens, gateway

  @Bean
  ChannelPolicy notificationChannelPolicy(NotificationProperties p, ResourceLoader loader) {
    return ChannelPolicyLoader.load(loader.getResource(p.channelPolicy()));
  }

  @Bean
  UnsubscribeTokens notificationUnsubscribeTokens(NotificationProperties p, Environment env) {
    String secret = p.unsubscribe().hmacSecret();
    if (secret == null || secret.isBlank()) {
      if (!env.acceptsProfiles(Profiles.of("local", "docker", "it"))) {
        throw new IllegalStateException(
            "jobsite.notification.unsubscribe.hmac-secret is required outside the local, docker"
                + " and it profiles");
      }
      secret = java.util.UUID.randomUUID() + "-" + java.util.UUID.randomUUID();
    }
    return new HmacUnsubscribeTokens(secret, p.unsubscribe().baseUrl());
  }

  /**
   * The gateway of the module: the guard around the bean named {@value #GATEWAY_DELEGATE} when one
   * exists (tests, later a provider), otherwise around the logging stub. {@code
   * jobsite.adapters.notification-gateway} may only name the stub in Phase 1.
   */
  @Bean
  @Primary
  NotificationGateway notificationGateway(
      BeanFactory beans, NotificationProperties p, Environment env) {
    String adapter = env.getProperty("jobsite.adapters.notification-gateway", "stub");
    if (!"stub".equals(adapter)) {
      throw new IllegalStateException(
          "jobsite.adapters.notification-gateway=" + adapter + " is not available in Phase 1");
    }
    NotificationGateway delegate =
        beans.containsBean(GATEWAY_DELEGATE)
            ? beans.getBean(GATEWAY_DELEGATE, NotificationGateway.class)
            : new LoggingStubNotificationGateway();
    return new GuardedNotificationGateway(delegate, p.gateway().timeout());
  }

  // ------------------------------------------------------------------ application

  @Bean
  NotificationSettings notificationSettings(NotificationProperties p) {
    return new NotificationSettings(
        p.maxPerUserPerDay(),
        p.retry().maxAttempts(),
        p.deletionSnapshotMaxDays(),
        p.delivery().batch(),
        p.delivery().lease(),
        p.digest().batch(),
        p.digest().maxBatches(),
        p.sms().senderId(),
        p.defaultLanguage());
  }

  @Bean
  NotificationDependencies notificationDependencies(
      NotificationTemplateRepository templates,
      NotificationPreferencesRepository preferences,
      JdbcInAppNotificationRepository inApp,
      JdbcDeliveryRepository deliveries,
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
      EventPublisherFactory publishers,
      RecipientLock lock) {
    return new NotificationDependencies(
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
        clock,
        ids,
        publishers.forModule(NotificationModule.ID),
        inApp,
        deliveries,
        lock);
  }

  @Bean
  HandlerSet notificationHandlers(NotificationDependencies deps, NotificationSettings settings) {
    return NotificationApplicationModule.handlers(deps, settings);
  }

  @Bean
  DeliveryWorker notificationDeliveryWorker(
      NotificationDependencies deps, CommandBus commands, NotificationSettings settings) {
    return NotificationApplicationModule.deliveryWorker(deps, commands, settings);
  }

  @Bean
  DigestScheduler notificationDigestScheduler(
      NotificationDependencies deps, CommandBus commands, NotificationSettings settings) {
    return NotificationApplicationModule.digestScheduler(deps, commands, settings);
  }

  @Bean
  DeletionSnapshotSweeper notificationDeletionSnapshotSweeper(
      NotificationDependencies deps, CommandBus commands, NotificationSettings settings) {
    return NotificationApplicationModule.deletionSnapshotSweeper(deps, commands, settings);
  }

  // ------------------------------------------------------------------ schedulers

  @Bean
  NotificationScheduler notificationDeliveryScheduler(
      DeliveryWorker worker, NotificationProperties p) {
    return NotificationScheduler.fixedDelay(
        "delivery", worker::runOnce, p.delivery().poll(), p.delivery().enabled());
  }

  @Bean
  NotificationScheduler notificationDigestRunner(
      DigestScheduler digest, NotificationProperties p, Clock clock) {
    return NotificationScheduler.cron(
        "digest", digest::runOnce, p.digest().cron(), clock, p.digest().enabled());
  }

  @Bean
  NotificationScheduler notificationSweeperRunner(
      DeletionSnapshotSweeper sweeper, NotificationProperties p, Clock clock) {
    return NotificationScheduler.cron(
        "sweeper", sweeper::runOnce, p.sweeper().cron(), clock, p.sweeper().enabled());
  }
}
