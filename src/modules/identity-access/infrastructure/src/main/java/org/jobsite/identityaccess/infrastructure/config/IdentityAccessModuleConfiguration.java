package org.jobsite.identityaccess.infrastructure.config;

import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.util.Arrays;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.buildingblocks.infrastructure.security.AuthenticatedRequestRefiner;
import org.jobsite.identityaccess.application.IdentityAccessApplicationModule;
import org.jobsite.identityaccess.application.IdentityAccessDependencies;
import org.jobsite.identityaccess.application.process.IdentityPurgeRunner;
import org.jobsite.identityaccess.contracts.api.ContactLookup;
import org.jobsite.identityaccess.contracts.api.IdentityAdministration;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;
import org.jobsite.identityaccess.domain.port.ExternalIdentityProvider;
import org.jobsite.identityaccess.domain.port.IdentityMessageSender;
import org.jobsite.identityaccess.domain.port.OtpCodeGenerator;
import org.jobsite.identityaccess.domain.port.SecretHasher;
import org.jobsite.identityaccess.domain.repository.AccessLogRepository;
import org.jobsite.identityaccess.domain.repository.MfaEnrollmentTicketRepository;
import org.jobsite.identityaccess.domain.repository.OtpChallengeRepository;
import org.jobsite.identityaccess.domain.repository.SecuritySettingRepository;
import org.jobsite.identityaccess.domain.repository.UserAccountRepository;
import org.jobsite.identityaccess.domain.repository.UserSessionRepository;
import org.jobsite.identityaccess.infrastructure.adapter.BCryptSecretHasher;
import org.jobsite.identityaccess.infrastructure.adapter.IdentitySessionRefiner;
import org.jobsite.identityaccess.infrastructure.adapter.KeycloakExternalIdentityProvider;
import org.jobsite.identityaccess.infrastructure.adapter.LocalExternalIdentityProvider;
import org.jobsite.identityaccess.infrastructure.adapter.LoggingMessageSender;
import org.jobsite.identityaccess.infrastructure.adapter.SecureRandomOtpCodeGenerator;
import org.jobsite.identityaccess.infrastructure.messaging.AccessLogRetentionScheduler;
import org.jobsite.identityaccess.infrastructure.messaging.IdentityPurgeScheduler;
import org.jobsite.identityaccess.infrastructure.persistence.AccessLogPartitionMaintainer;
import org.jobsite.identityaccess.infrastructure.persistence.JdbcAccessLogRepository;
import org.jobsite.identityaccess.infrastructure.persistence.JdbcMfaEnrollmentTicketRepository;
import org.jobsite.identityaccess.infrastructure.persistence.JdbcOtpChallengeRepository;
import org.jobsite.identityaccess.infrastructure.persistence.JdbcSecuritySettingRepository;
import org.jobsite.identityaccess.infrastructure.persistence.JdbcUserSessionRepository;
import org.jobsite.identityaccess.infrastructure.persistence.JpaUserAccountRepository;
import org.jobsite.identityaccess.infrastructure.persistence.TransactionalIndependentUnit;
import org.jobsite.identityaccess.infrastructure.persistence.UserAccountJpaEntity;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

/**
 * Spring wiring of BC-01 (Foundations §3.1, §5.8): module descriptor (Flyway {@code
 * db/migration/identity_access}), JPA entities, repositories, adapters selected by {@code
 * jobsite.adapters.*}, the {@link HandlerSet} with a {@code REQUIRES_NEW} independent unit, the
 * public API beans {@link IdentityProvider} and {@link ContactLookup} over the buses, the purge
 * scheduler and, in OIDC mode, the {@link AuthenticatedRequestRefiner}.
 */
@Configuration(proxyBeanMethods = false)
@EntityScan(basePackageClasses = UserAccountJpaEntity.class)
@EnableConfigurationProperties(IdentityAccessProperties.class)
@EnableScheduling
@Import({
  IdentityAccessModuleConfiguration.LocalIdentityProvider.class,
  IdentityAccessModuleConfiguration.KeycloakIdentityProvider.class,
  IdentityAccessModuleConfiguration.OidcRefinement.class
})
public class IdentityAccessModuleConfiguration {

  /** Profiles in which the stub adapters may run (Foundations §7.3). */
  static final Set<String> STUB_PROFILES = Set.of("local", "docker", "it");

  static void requireStubProfile(Environment environment, String what) {
    if (Arrays.stream(environment.getActiveProfiles()).noneMatch(STUB_PROFILES::contains)) {
      throw new IllegalStateException(
          what + " is allowed only with the profiles local, docker or it");
    }
  }

  @Bean
  ModuleDescriptor identityAccessModule() {
    return ModuleDescriptor.of(IdentityAccessModule.ID);
  }

  @Bean
  UserAccountRepository identityAccessUserAccountRepository(
      EntityManagerFactory emf, JdbcClient jdbc, Clock clock) {
    return new JpaUserAccountRepository(emf, jdbc, clock);
  }

  @Bean
  OtpChallengeRepository identityAccessOtpChallengeRepository(JdbcClient jdbc) {
    return new JdbcOtpChallengeRepository(jdbc);
  }

  @Bean
  UserSessionRepository identityAccessUserSessionRepository(JdbcClient jdbc) {
    return new JdbcUserSessionRepository(jdbc);
  }

  @Bean
  MfaEnrollmentTicketRepository identityAccessMfaEnrollmentTicketRepository(JdbcClient jdbc) {
    return new JdbcMfaEnrollmentTicketRepository(jdbc);
  }

  @Bean
  AccessLogRepository identityAccessAccessLogRepository(JdbcClient jdbc) {
    return new JdbcAccessLogRepository(jdbc);
  }

  @Bean
  SecuritySettingRepository identityAccessSecuritySettingRepository(JdbcClient jdbc) {
    return new JdbcSecuritySettingRepository(jdbc);
  }

  @Bean
  AccessLogPartitionMaintainer identityAccessPartitionMaintainer(JdbcClient jdbc, Clock clock) {
    return new AccessLogPartitionMaintainer(jdbc, clock);
  }

  /** P3-BC01-B2: runs once at startup, then daily (UTC). */
  @Bean(initMethod = "run")
  AccessLogRetentionScheduler identityAccessLogRetentionScheduler(
      AccessLogPartitionMaintainer maintainer, SecuritySettingRepository settings) {
    return new AccessLogRetentionScheduler(maintainer, settings);
  }

  @Bean
  SecretHasher identityAccessSecretHasher() {
    return new BCryptSecretHasher();
  }

  @Bean
  OtpCodeGenerator identityAccessOtpCodeGenerator() {
    return new SecureRandomOtpCodeGenerator();
  }

  /** Phase 1: the logging stub only (refused outside local/docker/it). */
  @Bean
  IdentityMessageSender identityAccessMessageSender(Environment environment) {
    String adapter = environment.getProperty("jobsite.adapters.message-sender", "logging");
    if (!"logging".equals(adapter)) {
      throw new IllegalStateException(
          "jobsite.adapters.message-sender must be logging in Phase 1, was " + adapter);
    }
    requireStubProfile(environment, "LoggingMessageSender");
    return new LoggingMessageSender();
  }

  @Bean
  IdentityAccessDependencies identityAccessDependencies(
      UserAccountRepository accounts,
      OtpChallengeRepository otpChallenges,
      UserSessionRepository sessions,
      MfaEnrollmentTicketRepository tickets,
      AccessLogRepository accessLog,
      SecuritySettingRepository settings,
      ExternalIdentityProvider idp,
      IdentityMessageSender sender,
      OtpCodeGenerator otp,
      SecretHasher hasher,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers,
      MessageContextHolder messageContext,
      IdentityAccessProperties properties) {
    return new IdentityAccessDependencies(
        accounts,
        otpChallenges,
        sessions,
        tickets,
        accessLog,
        settings,
        idp,
        sender,
        otp,
        hasher,
        clock,
        ids,
        publishers.forModule(IdentityAccessModule.ID),
        messageContext,
        properties.publicBaseUrl());
  }

  @Bean
  HandlerSet identityAccessHandlers(
      IdentityAccessDependencies deps, PlatformTransactionManager transactions) {
    return IdentityAccessApplicationModule.handlers(
        deps, new TransactionalIndependentUnit(transactions));
  }

  @Bean
  IdentityProvider identityProvider(CommandBus commands, QueryBus queries) {
    return IdentityAccessApplicationModule.identityProvider(commands, queries);
  }

  @Bean
  IdentityAdministration identityAdministration(CommandBus commands, QueryBus queries) {
    return IdentityAccessApplicationModule.identityAdministration(commands, queries);
  }

  @Bean
  ContactLookup contactLookup(QueryBus queries) {
    return IdentityAccessApplicationModule.contactLookup(queries);
  }

  @Bean
  IdentityPurgeScheduler identityPurgeScheduler(
      IdentityAccessDependencies deps, CommandBus commands) {
    IdentityPurgeRunner runner = IdentityAccessApplicationModule.purgeRunner(deps, commands);
    return new IdentityPurgeScheduler(runner);
  }

  @Bean
  BootstrapAdminInitializer identityAccessBootstrapAdmin(
      CommandBus commands, IdentityAccessProperties properties) {
    return new BootstrapAdminInitializer(commands, properties.bootstrapAdmin());
  }

  /** {@code jobsite.adapters.identity-provider=stub} (default in Phase 1). */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnProperty(
      name = "jobsite.adapters.identity-provider",
      havingValue = "stub",
      matchIfMissing = true)
  static class LocalIdentityProvider {

    @Bean
    LocalExternalIdentityProvider identityAccessExternalIdentityProvider(
        JdbcClient jdbc,
        Clock clock,
        IdGenerator ids,
        IdentityAccessProperties properties,
        Environment env) {
      requireStubProfile(env, "jobsite.adapters.identity-provider=stub");
      return new LocalExternalIdentityProvider(
          jdbc, clock, ids, properties.localIdp().issuer(), properties.localIdp().secret());
    }

    /** Accepts the module-signed tokens in OIDC mode (Q-BC01-P03). */
    @Bean
    JwtDecoder identityAccessJwtDecoder(LocalExternalIdentityProvider idp) {
      return idp.jwtDecoder();
    }
  }

  /** {@code jobsite.adapters.identity-provider=keycloak} (Q-BC01-P07). */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnProperty(name = "jobsite.adapters.identity-provider", havingValue = "keycloak")
  static class KeycloakIdentityProvider {

    @Bean
    ExternalIdentityProvider identityAccessExternalIdentityProvider(
        ObjectProvider<RestClient.Builder> builders,
        Clock clock,
        IdentityAccessProperties properties) {
      IdentityAccessProperties.Keycloak k = properties.keycloak();
      String mfaSecret = properties.mfaSecret();
      if (mfaSecret == null || mfaSecret.isBlank()) {
        // S7c: a dedicated secret is required before production (T-BC01-I11 sets none yet)
        org.slf4j.LoggerFactory.getLogger(IdentityAccessModuleConfiguration.class)
            .warn(
                "jobsite.identity-access.mfa-secret is not set: TOTP secrets are encrypted with a"
                    + " key derived from the Keycloak client secret; rotating it breaks MFA");
        mfaSecret = k.clientSecret();
      }
      return new KeycloakExternalIdentityProvider(
          builders.getIfAvailable(RestClient::builder),
          k.baseUrl(),
          k.realm(),
          k.clientId(),
          k.clientSecret(),
          clock,
          mfaSecret);
    }
  }

  /** The per-request refiner in OIDC mode (stub-header requests carry no IAM session). */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnProperty(
      name = "jobsite.security.mode",
      havingValue = "oidc",
      matchIfMissing = true)
  static class OidcRefinement {

    @Bean
    AuthenticatedRequestRefiner identityAccessRequestRefiner(CommandBus commands) {
      return new IdentitySessionRefiner(commands);
    }
  }
}
