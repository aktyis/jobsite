package org.jobsite.matching.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.ZoneId;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.cvjobanalysis.contracts.api.MatchingProfileReader;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.matching.application.MatchingApplicationModule;
import org.jobsite.matching.application.MatchingDependencies;
import org.jobsite.matching.application.MatchingSettings;
import org.jobsite.matching.application.command.BehaviorSignalInboxPurger;
import org.jobsite.matching.application.process.RecalculationWorker;
import org.jobsite.matching.application.process.WeeklyRecommendationRunner;
import org.jobsite.matching.contracts.api.MatchingPolicyAdminApi;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.jobsite.matching.domain.port.EmployerMembershipPort;
import org.jobsite.matching.domain.port.MatchingProfileSource;
import org.jobsite.matching.domain.port.SeekerLock;
import org.jobsite.matching.domain.port.TaxonomyCodeChecker;
import org.jobsite.matching.domain.repository.BehaviorProfileRepository;
import org.jobsite.matching.domain.repository.JobMatchingViewRepository;
import org.jobsite.matching.domain.repository.JobQualificationRequirementRepository;
import org.jobsite.matching.domain.repository.MatchOutcomeRepository;
import org.jobsite.matching.domain.repository.MatchRepository;
import org.jobsite.matching.domain.repository.MatchingPolicyRepository;
import org.jobsite.matching.domain.repository.PurgedSeekerRepository;
import org.jobsite.matching.domain.repository.RecalculationTaskRepository;
import org.jobsite.matching.domain.repository.RecommendationRepository;
import org.jobsite.matching.domain.repository.SeekerMatchingViewRepository;
import org.jobsite.matching.domain.repository.ShortlistRepository;
import org.jobsite.matching.domain.repository.TalentPoolRepository;
import org.jobsite.matching.domain.repository.WeeklyBatchRunRepository;
import org.jobsite.matching.domain.service.MatchScoringService;
import org.jobsite.matching.domain.service.RuleBasedMatchScoringService;
import org.jobsite.matching.infrastructure.adapter.EmployerMembershipAdapter;
import org.jobsite.matching.infrastructure.adapter.MatchingPolicyAdminFacade;
import org.jobsite.matching.infrastructure.adapter.MatchingProfileSourceAdapter;
import org.jobsite.matching.infrastructure.adapter.RankedResultsReaderFacade;
import org.jobsite.matching.infrastructure.adapter.TaxonomyCodeCheckerAdapter;
import org.jobsite.matching.infrastructure.messaging.RecalculationScheduler;
import org.jobsite.matching.infrastructure.messaging.WeeklyRecommendationScheduler;
import org.jobsite.matching.infrastructure.persistence.JdbcBehaviorProfileRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcBehaviorSignalInboxPurger;
import org.jobsite.matching.infrastructure.persistence.JdbcJobMatchingViewRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcJobQualificationRequirementRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcMatchOutcomeRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcMatchRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcMatchingPolicyRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcPurgedSeekerRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcRecalculationTaskRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcRecommendationRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcSeekerLock;
import org.jobsite.matching.infrastructure.persistence.JdbcSeekerMatchingViewRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcShortlistRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcTalentPoolRepository;
import org.jobsite.matching.infrastructure.persistence.JdbcWeeklyBatchRunRepository;
import org.jobsite.matching.infrastructure.persistence.MatchingJson;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Spring wiring of BC-11: module descriptor (Flyway schema matching), JDBC repositories, adapters
 * onto BC-02, BC-05 and BC-09 (resolved at call time), the handler set, the two contracts.api
 * facades, the recalculation worker and the weekly runner with their schedulers. No bean calls a
 * bus, a provider or the policy in its constructor.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MatchingProperties.class)
public class MatchingModuleConfiguration {

  @Bean
  ModuleDescriptor matchingModule() {
    return ModuleDescriptor.of(MatchingModule.ID);
  }

  @Bean
  MatchingJson matchingJson(ObjectMapper mapper) {
    return new MatchingJson(mapper);
  }

  @Bean
  MatchingPolicyRepository matchingPolicyRepository(JdbcClient jdbc, MatchingJson json) {
    return new JdbcMatchingPolicyRepository(jdbc, json);
  }

  @Bean
  MatchRepository matchingMatchRepository(JdbcClient jdbc, MatchingJson json) {
    return new JdbcMatchRepository(jdbc, json);
  }

  @Bean
  ShortlistRepository matchingShortlistRepository(JdbcClient jdbc) {
    return new JdbcShortlistRepository(jdbc);
  }

  @Bean
  TalentPoolRepository matchingTalentPoolRepository(JdbcClient jdbc) {
    return new JdbcTalentPoolRepository(jdbc);
  }

  @Bean
  JobQualificationRequirementRepository matchingQualificationRepository(JdbcClient jdbc) {
    return new JdbcJobQualificationRequirementRepository(jdbc);
  }

  @Bean
  RecommendationRepository matchingRecommendationRepository(JdbcClient jdbc, MatchingJson json) {
    return new JdbcRecommendationRepository(jdbc, json);
  }

  @Bean
  SeekerMatchingViewRepository matchingSeekerViewRepository(JdbcClient jdbc, MatchingJson json) {
    return new JdbcSeekerMatchingViewRepository(jdbc, json);
  }

  @Bean
  JobMatchingViewRepository matchingJobViewRepository(JdbcClient jdbc, MatchingJson json) {
    return new JdbcJobMatchingViewRepository(jdbc, json);
  }

  @Bean
  BehaviorProfileRepository matchingBehaviorProfileRepository(JdbcClient jdbc) {
    return new JdbcBehaviorProfileRepository(jdbc);
  }

  @Bean
  MatchOutcomeRepository matchingOutcomeRepository(JdbcClient jdbc) {
    return new JdbcMatchOutcomeRepository(jdbc);
  }

  @Bean
  RecalculationTaskRepository matchingTaskRepository(JdbcClient jdbc) {
    return new JdbcRecalculationTaskRepository(jdbc);
  }

  @Bean
  PurgedSeekerRepository matchingPurgedSeekerRepository(JdbcClient jdbc) {
    return new JdbcPurgedSeekerRepository(jdbc);
  }

  @Bean
  WeeklyBatchRunRepository matchingWeeklyBatchRunRepository(JdbcClient jdbc) {
    return new JdbcWeeklyBatchRunRepository(jdbc);
  }

  @Bean
  SeekerLock matchingSeekerLock(JdbcClient jdbc) {
    return new JdbcSeekerLock(jdbc);
  }

  @Bean
  BehaviorSignalInboxPurger matchingInboxPurger(JdbcClient jdbc) {
    return new JdbcBehaviorSignalInboxPurger(jdbc);
  }

  @Bean
  MatchingProfileSource matchingProfileSource(ObjectProvider<MatchingProfileReader> upstream) {
    return new MatchingProfileSourceAdapter(upstream);
  }

  @Bean
  EmployerMembershipPort matchingMembershipPort(ObjectProvider<EmployerMembershipReader> upstream) {
    return new EmployerMembershipAdapter(upstream);
  }

  @Bean
  TaxonomyCodeChecker matchingTaxonomyChecker(ObjectProvider<TaxonomyReader> upstream) {
    return new TaxonomyCodeCheckerAdapter(upstream);
  }

  @Bean
  MatchScoringService matchingScoringService() {
    return new RuleBasedMatchScoringService();
  }

  @Bean
  MatchingSettings matchingSettings(MatchingProperties p) {
    return new MatchingSettings(
        p.recalculationChunkSize(),
        p.defaultVisible(),
        p.weeklyBatch(),
        p.worker().maxAttempts(),
        p.worker().lease());
  }

  @Bean
  MatchingDependencies matchingDependencies(
      MatchingPolicyRepository policies,
      MatchRepository matches,
      ShortlistRepository shortlists,
      TalentPoolRepository talentPools,
      JobQualificationRequirementRepository qualificationRequirements,
      RecommendationRepository recommendations,
      SeekerMatchingViewRepository seekerViews,
      JobMatchingViewRepository jobViews,
      BehaviorProfileRepository behaviorProfiles,
      MatchOutcomeRepository outcomes,
      RecalculationTaskRepository tasks,
      PurgedSeekerRepository purgedSeekers,
      WeeklyBatchRunRepository weeklyRuns,
      MatchingProfileSource profileSource,
      EmployerMembershipPort memberships,
      TaxonomyCodeChecker taxonomy,
      SeekerLock seekerLock,
      BehaviorSignalInboxPurger inboxPurger,
      MatchScoringService scoring,
      MatchingSettings settings,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers) {
    return new MatchingDependencies(
        policies,
        matches,
        shortlists,
        talentPools,
        qualificationRequirements,
        recommendations,
        seekerViews,
        jobViews,
        behaviorProfiles,
        outcomes,
        tasks,
        purgedSeekers,
        weeklyRuns,
        profileSource,
        memberships,
        taxonomy,
        seekerLock,
        inboxPurger,
        scoring,
        settings,
        clock,
        ids,
        publishers.forModule(MatchingModule.ID));
  }

  @Bean
  HandlerSet matchingHandlers(MatchingDependencies deps) {
    return MatchingApplicationModule.handlers(deps);
  }

  @Bean
  RankedResultsReader matchingRankedResultsReader(QueryBus queries) {
    return new RankedResultsReaderFacade(queries);
  }

  @Bean
  MatchingPolicyAdminApi matchingPolicyAdminApi(
      CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    return new MatchingPolicyAdminFacade(commands, queries, currentUser);
  }

  @Bean
  RecalculationWorker matchingRecalculationWorker(MatchingDependencies deps, CommandBus commands) {
    return MatchingApplicationModule.recalculationWorker(deps, commands);
  }

  @Bean
  WeeklyRecommendationRunner matchingWeeklyRunner(MatchingDependencies deps, CommandBus commands) {
    return MatchingApplicationModule.weeklyRecommendationRunner(deps, commands);
  }

  @Bean
  RecalculationScheduler matchingRecalculationScheduler(
      RecalculationWorker worker, MatchingProperties p) {
    return new RecalculationScheduler(worker, p.worker().pollInterval()) {
      @Override
      public synchronized void start() {
        if (p.worker().enabled()) {
          super.start();
        }
      }
    };
  }

  @Bean
  WeeklyRecommendationScheduler matchingWeeklyScheduler(
      WeeklyRecommendationRunner runner, MatchingProperties p, Clock clock) {
    return new WeeklyRecommendationScheduler(
        runner, p.weeklyCron(), ZoneId.of(p.weeklyZone()), clock);
  }
}
