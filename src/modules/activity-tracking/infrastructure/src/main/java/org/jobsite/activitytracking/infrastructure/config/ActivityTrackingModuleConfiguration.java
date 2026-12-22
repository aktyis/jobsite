package org.jobsite.activitytracking.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import org.jobsite.activitytracking.application.ActivityTrackingApplicationModule;
import org.jobsite.activitytracking.application.ActivityTrackingDependencies;
import org.jobsite.activitytracking.application.ActivityTrackingSettings;
import org.jobsite.activitytracking.application.process.RetentionPurgeProcess;
import org.jobsite.activitytracking.contracts.api.ActivityReportReader;
import org.jobsite.activitytracking.contracts.api.PurgeRunReader;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.SignalType;
import org.jobsite.activitytracking.domain.policy.RetentionPolicy;
import org.jobsite.activitytracking.domain.policy.SignalWeightingPolicy;
import org.jobsite.activitytracking.domain.repository.ActivityRecordRepository;
import org.jobsite.activitytracking.domain.repository.ActivityReportRepository;
import org.jobsite.activitytracking.domain.repository.PurgeRunRepository;
import org.jobsite.activitytracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.activitytracking.domain.repository.SeekerConsentRepository;
import org.jobsite.activitytracking.infrastructure.messaging.ActivityPartitionMaintainer;
import org.jobsite.activitytracking.infrastructure.messaging.RetentionPurgeScheduler;
import org.jobsite.activitytracking.infrastructure.persistence.JdbcActivityRecordRepository;
import org.jobsite.activitytracking.infrastructure.persistence.JdbcActivityReportRepository;
import org.jobsite.activitytracking.infrastructure.persistence.JdbcPurgeRunRepository;
import org.jobsite.activitytracking.infrastructure.persistence.JdbcPurgedSeekerRepository;
import org.jobsite.activitytracking.infrastructure.persistence.JdbcSeekerConsentRepository;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Spring wiring of BC-10 (Foundations §3.1, §5.8): module descriptor (Flyway schema {@code
 * activity_tracking}), JDBC repositories, the settings built from properties, the {@link
 * HandlerSet}, the {@code contracts.api} readers, the retention process, its scheduler and the
 * partition maintainer. Nothing here calls a bus while the context is built.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ActivityTrackingProperties.class)
public class ActivityTrackingModuleConfiguration {

  @Bean
  ModuleDescriptor activityTrackingModule() {
    return ModuleDescriptor.of(ActivityTrackingModule.ID);
  }

  @Bean
  ActivityRecordRepository activityRecordRepository(JdbcClient jdbc, ObjectMapper json) {
    return new JdbcActivityRecordRepository(jdbc, json);
  }

  @Bean
  SeekerConsentRepository seekerConsentRepository(JdbcClient jdbc) {
    return new JdbcSeekerConsentRepository(jdbc);
  }

  @Bean
  PurgedSeekerRepository purgedSeekerRepository(JdbcClient jdbc) {
    return new JdbcPurgedSeekerRepository(jdbc);
  }

  @Bean
  PurgeRunRepository purgeRunRepository(JdbcClient jdbc, ObjectMapper json) {
    return new JdbcPurgeRunRepository(jdbc, json);
  }

  @Bean
  ActivityReportRepository activityReportRepository(JdbcClient jdbc) {
    return new JdbcActivityReportRepository(jdbc);
  }

  @Bean
  ActivityTrackingSettings activityTrackingSettings(
      ActivityTrackingProperties properties,
      @Value("${jobsite.retention.activity-days:365}") int retentionDays) {
    Map<SignalType, Double> weights = SignalWeightingPolicy.defaultWeights();
    weights.putAll(properties.signalWeights());
    Map<ActivityType, Duration> overrides = new EnumMap<>(ActivityType.class);
    overrides.putAll(properties.retention());
    return new ActivityTrackingSettings(
        SignalWeightingPolicy.of(weights),
        RetentionPolicy.of(Duration.ofDays(retentionDays), overrides),
        properties.purgeBatchSize());
  }

  @Bean
  ActivityTrackingDependencies activityTrackingDependencies(
      ActivityRecordRepository records,
      SeekerConsentRepository consents,
      PurgedSeekerRepository purgedSeekers,
      PurgeRunRepository purgeRuns,
      ActivityReportRepository reports,
      ActivityTrackingSettings settings,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers) {
    return new ActivityTrackingDependencies(
        records,
        consents,
        purgedSeekers,
        purgeRuns,
        reports,
        settings,
        clock,
        ids,
        publishers.forModule(ActivityTrackingModule.ID));
  }

  @Bean
  HandlerSet activityTrackingHandlers(ActivityTrackingDependencies deps) {
    return ActivityTrackingApplicationModule.handlers(deps);
  }

  @Bean
  ActivityReportReader activityReportReader(QueryBus queries) {
    return ActivityTrackingApplicationModule.reportReader(queries);
  }

  @Bean
  PurgeRunReader purgeRunReader(QueryBus queries) {
    return ActivityTrackingApplicationModule.purgeRunReader(queries);
  }

  @Bean
  RetentionPurgeProcess retentionPurgeProcess(
      ActivityTrackingDependencies deps, CommandBus commands) {
    return ActivityTrackingApplicationModule.retentionPurgeProcess(deps, commands);
  }

  @Bean
  ActivityPartitionMaintainer activityPartitionMaintainer(
      JdbcClient jdbc, Clock clock, ActivityTrackingProperties properties) {
    return new ActivityPartitionMaintainer(jdbc, clock, properties.partitionsAhead());
  }

  @Bean
  RetentionPurgeScheduler retentionPurgeScheduler(
      RetentionPurgeProcess process,
      ActivityPartitionMaintainer maintainer,
      Clock clock,
      ActivityTrackingProperties properties) {
    return new RetentionPurgeScheduler(process, maintainer, clock, properties.purgeCron());
  }
}
