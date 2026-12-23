package org.jobsite.buildingblocks.infrastructure;

import com.zaxxer.hikari.HikariDataSource;
import java.time.Clock;
import java.util.List;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.json.KernelJacksonModule;
import org.jobsite.buildingblocks.infrastructure.messaging.ExecutionScope;
import org.jobsite.buildingblocks.infrastructure.messaging.HandlerRegistryProvider;
import org.jobsite.buildingblocks.infrastructure.messaging.InProcessMessageTransport;
import org.jobsite.buildingblocks.infrastructure.messaging.InboxDeadLetterMetrics;
import org.jobsite.buildingblocks.infrastructure.messaging.InboxEndpoint;
import org.jobsite.buildingblocks.infrastructure.messaging.InboxEndpointGuard;
import org.jobsite.buildingblocks.infrastructure.messaging.InboxProcessor;
import org.jobsite.buildingblocks.infrastructure.messaging.InboxRetentionJob;
import org.jobsite.buildingblocks.infrastructure.messaging.InboxRetentionProperties;
import org.jobsite.buildingblocks.infrastructure.messaging.JacksonEventSerializer;
import org.jobsite.buildingblocks.infrastructure.messaging.JdbcInboxStore;
import org.jobsite.buildingblocks.infrastructure.messaging.JdbcOutboxStore;
import org.jobsite.buildingblocks.infrastructure.messaging.KernelSubscriptionRegistry;
import org.jobsite.buildingblocks.infrastructure.messaging.MessageRetentionJob;
import org.jobsite.buildingblocks.infrastructure.messaging.MessageRetentionProperties;
import org.jobsite.buildingblocks.infrastructure.messaging.MessagingHealthIndicator;
import org.jobsite.buildingblocks.infrastructure.messaging.MessagingProperties;
import org.jobsite.buildingblocks.infrastructure.messaging.MessagingSignals;
import org.jobsite.buildingblocks.infrastructure.messaging.OutboxRelay;
import org.jobsite.buildingblocks.infrastructure.messaging.RoundLimiter;
import org.jobsite.buildingblocks.infrastructure.messaging.ScopedMessageContextHolder;
import org.jobsite.buildingblocks.infrastructure.messaging.TransactionalCommandBus;
import org.jobsite.buildingblocks.infrastructure.messaging.TransactionalQueryBus;
import org.jobsite.buildingblocks.infrastructure.security.SecurityConfiguration;
import org.jobsite.buildingblocks.infrastructure.web.WebConfiguration;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * The kernel's Spring wiring (Foundations §5.8), imported by the host and by integration tests
 * ({@code @Import(KernelInfrastructureConfiguration.class)}): {@link Clock} (UTC), {@link
 * IdGenerator}, the buses, the outbox publisher factory, relay and inbox processor, the per-schema
 * Flyway migrator, Jackson support, problem+json mapping and the security filter chain.
 *
 * <p>{@link Clock} and {@link IdGenerator} are plain beans: an integration test that needs a {@code
 * MutableClock} or {@code SequentialIdGenerator} declares its own bean with {@code @Primary}
 * (review N6).
 *
 * <p>Modules contribute {@link ModuleDescriptor} and {@link HandlerSet} beans from their {@code
 * <Pkg>ModuleConfiguration}. The relay and the inbox processor start after the context is
 * refreshed, i.e. after every schema has been migrated.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({
  MessagingProperties.class,
  InboxRetentionProperties.class,
  MessageRetentionProperties.class
})
@Import({WebConfiguration.class, SecurityConfiguration.class})
public class KernelInfrastructureConfiguration {

  /** Hikari's default maximum pool size, used when the pool size is not configured. */
  static final int DEFAULT_POOL_SIZE = 10;

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  IdGenerator idGenerator() {
    return new RandomIdGenerator();
  }

  /** Registered with Spring Boot's ObjectMapper: typed IDs as plain strings on the wire (§3.6). */
  @Bean
  KernelJacksonModule kernelJacksonModule() {
    return new KernelJacksonModule();
  }

  // ---------------------------------------------------------------- handlers and buses

  @Bean
  ExecutionScope executionScope() {
    return new ExecutionScope();
  }

  @Bean
  HandlerRegistryProvider handlerRegistryProvider(
      ObjectProvider<HandlerSet> handlerSets, ObjectProvider<ModuleDescriptor> descriptors) {
    return new HandlerRegistryProvider(
        handlerSets,
        () -> descriptors.orderedStream().map(ModuleDescriptor::id).collect(Collectors.toSet()));
  }

  /**
   * Shared bound on concurrent messaging rounds, derived from the Hikari pool size (§L P1-REV-POOL;
   * formula in {@link RoundLimiter}).
   */
  @Bean
  RoundLimiter messagingRoundLimiter(DataSource dataSource, MessagingProperties properties) {
    int pool = DEFAULT_POOL_SIZE;
    if (dataSource instanceof HikariDataSource hikari && hikari.getMaximumPoolSize() > 0) {
      pool = hikari.getMaximumPoolSize();
    }
    return RoundLimiter.forPool(pool, properties.maxConcurrentRounds());
  }

  @Bean
  TransactionalCommandBus commandBus(
      HandlerRegistryProvider handlers,
      PlatformTransactionManager transactions,
      ExecutionScope scope,
      CurrentUser currentUser,
      IdGenerator ids) {
    return new TransactionalCommandBus(handlers, transactions, scope, currentUser, ids);
  }

  @Bean
  TransactionalQueryBus queryBus(
      HandlerRegistryProvider handlers,
      PlatformTransactionManager transactions,
      DataSource dataSource,
      ExecutionScope scope,
      CurrentUser currentUser,
      IdGenerator ids) {
    return new TransactionalQueryBus(handlers, transactions, dataSource, scope, currentUser, ids);
  }

  @Bean
  ScopedMessageContextHolder messageContextHolder(
      ExecutionScope scope, CurrentUser currentUser, IdGenerator ids) {
    return new ScopedMessageContextHolder(scope, currentUser, ids);
  }

  // ---------------------------------------------------------------- outbox and inbox

  @Bean
  KernelSubscriptionRegistry subscriptionRegistry(HandlerRegistryProvider handlers) {
    return new KernelSubscriptionRegistry(handlers);
  }

  @Bean
  JacksonEventSerializer eventSerializer() {
    return new JacksonEventSerializer();
  }

  @Bean
  MessagingSignals messagingSignals() {
    return new MessagingSignals();
  }

  @Bean
  JdbcOutboxStore outboxStore(
      DataSource dataSource,
      JacksonEventSerializer serializer,
      KernelSubscriptionRegistry subscriptions,
      Clock clock) {
    return new JdbcOutboxStore(dataSource, serializer, subscriptions, clock);
  }

  @Bean
  JdbcInboxStore inboxStore(
      DataSource dataSource,
      JacksonEventSerializer serializer,
      KernelSubscriptionRegistry subscriptions,
      Clock clock) {
    return new JdbcInboxStore(dataSource, serializer, subscriptions, clock);
  }

  @Bean
  EventPublisherFactory eventPublisherFactory(
      JdbcOutboxStore store,
      ExecutionScope scope,
      Clock clock,
      IdGenerator ids,
      MessagingSignals signals) {
    return new EventPublisherFactory(store, scope, clock, ids, signals);
  }

  @Bean
  InProcessMessageTransport messageTransport(
      JdbcInboxStore inbox,
      KernelSubscriptionRegistry subscriptions,
      PlatformTransactionManager transactions,
      MessagingSignals signals) {
    return new InProcessMessageTransport(inbox, subscriptions, transactions, signals);
  }

  /** Migrates every module schema when created, i.e. before the relay starts (§7.4). */
  @Bean
  ModuleFlywayMigrator moduleFlywayMigrator(
      DataSource dataSource, ObjectProvider<ModuleDescriptor> descriptors) {
    return new ModuleFlywayMigrator(dataSource, descriptors.orderedStream().toList());
  }

  @Bean
  OutboxRelay outboxRelay(
      ModuleFlywayMigrator migrator,
      JdbcOutboxStore store,
      InProcessMessageTransport transport,
      PlatformTransactionManager transactions,
      Clock clock,
      MessagingProperties properties,
      MessagingSignals signals,
      RoundLimiter limiter) {
    return new OutboxRelay(
        moduleIds(migrator), store, transport, transactions, clock, properties, signals, limiter);
  }

  @Bean
  InboxProcessor inboxProcessor(
      ModuleFlywayMigrator migrator,
      JdbcInboxStore store,
      HandlerRegistryProvider handlers,
      ExecutionScope scope,
      PlatformTransactionManager transactions,
      Clock clock,
      MessagingProperties properties,
      MessagingSignals signals,
      RoundLimiter limiter) {
    return new InboxProcessor(
        moduleIds(migrator),
        store,
        handlers,
        scope,
        transactions,
        clock,
        properties,
        signals,
        limiter);
  }

  /** Deletes old PROCESSED inbox rows; FAILED and REJECTED rows are kept (§M G1-RET). */
  @Bean
  InboxRetentionJob inboxRetentionJob(
      ModuleFlywayMigrator migrator,
      JdbcInboxStore store,
      Clock clock,
      InboxRetentionProperties properties,
      RoundLimiter limiter) {
    return new InboxRetentionJob(moduleIds(migrator), store, clock, properties, limiter);
  }

  /**
   * Deletes old PUBLISHED outbox rows and scrubs the payloads of old PROCESSED/REJECTED inbox rows
   * (P3-OUTBOX-PII; {@code jobsite.messaging.retention.*}, 14-day defaults pending legal/privacy).
   */
  @Bean
  MessageRetentionJob messageRetentionJob(
      ModuleFlywayMigrator migrator,
      JdbcOutboxStore outbox,
      JdbcInboxStore inbox,
      Clock clock,
      MessageRetentionProperties properties,
      RoundLimiter limiter) {
    return new MessageRetentionJob(moduleIds(migrator), outbox, inbox, clock, properties, limiter);
  }

  /**
   * Dead-letter list and replay in every profile (§6.3 item 8, questions.md §N Q-SAGA-02): ADMIN
   * with MFA; outside the developer profiles only on a separate management port, refused at startup
   * otherwise ({@link InboxEndpointGuard}).
   */
  @Bean
  InboxEndpoint inboxEndpoint(
      Environment environment,
      ModuleFlywayMigrator migrator,
      JdbcInboxStore store,
      InboxProcessor processor,
      CurrentUser currentUser) {
    InboxEndpointGuard.requireManagementPort(environment);
    return new InboxEndpoint(moduleIds(migrator), store, processor, currentUser);
  }

  @Bean
  MessagingHealthIndicator messagingHealthIndicator(
      ModuleFlywayMigrator migrator,
      JdbcOutboxStore outbox,
      JdbcInboxStore inbox,
      OutboxRelay relay,
      InboxProcessor processor) {
    return new MessagingHealthIndicator(moduleIds(migrator), outbox, inbox, relay, processor);
  }

  @Bean
  InboxDeadLetterMetrics inboxDeadLetterMetrics(
      HandlerRegistryProvider handlers, JdbcInboxStore inbox) {
    return new InboxDeadLetterMetrics(handlers, inbox);
  }

  private static List<ModuleId> moduleIds(ModuleFlywayMigrator migrator) {
    return migrator.modules().stream().map(ModuleDescriptor::id).toList();
  }
}
