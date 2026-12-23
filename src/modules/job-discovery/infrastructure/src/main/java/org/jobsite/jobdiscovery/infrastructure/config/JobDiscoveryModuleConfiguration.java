package org.jobsite.jobdiscovery.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.jobdiscovery.application.JobDiscoveryApplicationModule;
import org.jobsite.jobdiscovery.application.JobDiscoveryDependencies;
import org.jobsite.jobdiscovery.application.JobDiscoverySettings;
import org.jobsite.jobdiscovery.application.command.PercolatorSync;
import org.jobsite.jobdiscovery.domain.port.EmployerPublicProfilePort;
import org.jobsite.jobdiscovery.domain.port.FeaturedJobsPort;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;
import org.jobsite.jobdiscovery.domain.port.JobPostingReaderPort;
import org.jobsite.jobdiscovery.domain.port.LogoUrlPort;
import org.jobsite.jobdiscovery.domain.port.MatchingQueryPort;
import org.jobsite.jobdiscovery.domain.port.QueryUnderstandingPort;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.domain.port.SeekerLock;
import org.jobsite.jobdiscovery.domain.port.TaxonomyPort;
import org.jobsite.jobdiscovery.domain.repository.InterestedListRepository;
import org.jobsite.jobdiscovery.domain.repository.PurgedSeekerRepository;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchMatchRepository;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.jobsite.jobdiscovery.domain.repository.SeekerAlertStateRepository;
import org.jobsite.jobdiscovery.domain.service.JobSearchQueryBuilder;
import org.jobsite.jobdiscovery.infrastructure.adapter.AfterCommitSavedSearchQueryIndex;
import org.jobsite.jobdiscovery.infrastructure.adapter.OpenSearchHealthIndicator;
import org.jobsite.jobdiscovery.infrastructure.adapter.OpenSearchHttp;
import org.jobsite.jobdiscovery.infrastructure.adapter.OpenSearchIndexInitializer;
import org.jobsite.jobdiscovery.infrastructure.adapter.OpenSearchJobListingIndex;
import org.jobsite.jobdiscovery.infrastructure.adapter.OpenSearchSavedSearchQueryIndex;
import org.jobsite.jobdiscovery.infrastructure.adapter.UpstreamAdaptersConfiguration;
import org.jobsite.jobdiscovery.infrastructure.messaging.SavedSearchIndexReconciler;
import org.jobsite.jobdiscovery.infrastructure.persistence.CriteriaJson;
import org.jobsite.jobdiscovery.infrastructure.persistence.JdbcInterestedListRepository;
import org.jobsite.jobdiscovery.infrastructure.persistence.JdbcPurgedSeekerRepository;
import org.jobsite.jobdiscovery.infrastructure.persistence.JdbcSavedSearchMatchRepository;
import org.jobsite.jobdiscovery.infrastructure.persistence.JdbcSavedSearchRepository;
import org.jobsite.jobdiscovery.infrastructure.persistence.JdbcSeekerAlertStateRepository;
import org.jobsite.jobdiscovery.infrastructure.persistence.JdbcSeekerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Spring wiring of BC-12: the module descriptor (Flyway schema job_discovery), JDBC repositories,
 * the OpenSearch adapters, adapters onto the BC-02, 03, 05, 06, 07, 09 and 11 public APIs (resolved
 * at call time) and the handler set. No bean calls a bus or an upstream in its constructor. The
 * OpenSearch index initializer is not fatal by default (P06).
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JobDiscoveryProperties.class)
@Import(UpstreamAdaptersConfiguration.class)
public class JobDiscoveryModuleConfiguration {

  @Bean
  ModuleDescriptor jobDiscoveryModule() {
    return ModuleDescriptor.of(JobDiscoveryModule.ID);
  }

  @Bean
  CriteriaJson jobDiscoveryCriteriaJson(ObjectMapper mapper) {
    return new CriteriaJson(mapper);
  }

  @Bean
  InterestedListRepository jobDiscoveryInterestedLists(JdbcClient jdbc) {
    return new JdbcInterestedListRepository(jdbc);
  }

  @Bean
  SavedSearchRepository jobDiscoverySavedSearches(JdbcClient jdbc, CriteriaJson json) {
    return new JdbcSavedSearchRepository(jdbc, json);
  }

  @Bean
  SeekerAlertStateRepository jobDiscoveryAlertStates(JdbcClient jdbc) {
    return new JdbcSeekerAlertStateRepository(jdbc);
  }

  @Bean
  SavedSearchMatchRepository jobDiscoverySavedSearchMatches(JdbcClient jdbc) {
    return new JdbcSavedSearchMatchRepository(jdbc);
  }

  @Bean
  PurgedSeekerRepository jobDiscoveryPurgedSeekers(JdbcClient jdbc) {
    return new JdbcPurgedSeekerRepository(jdbc);
  }

  @Bean
  SeekerLock jobDiscoverySeekerLock(JdbcClient jdbc) {
    return new JdbcSeekerLock(jdbc);
  }

  @Bean
  OpenSearchHttp jobDiscoveryOpenSearchHttp(
      @Value("${jobsite.opensearch.url:http://localhost:9200}") String url,
      @Value("${jobsite.opensearch.username:}") String username,
      @Value("${jobsite.opensearch.password:}") String password,
      @Value("${jobsite.opensearch.api-key:}") String apiKey,
      @Value("${jobsite.opensearch.truststore.path:}") String truststorePath,
      @Value("${jobsite.opensearch.truststore.password:}") String truststorePassword,
      ObjectMapper mapper,
      JobDiscoveryProperties p) {
    return new OpenSearchHttp(
        url,
        mapper,
        p.opensearch().requestTimeout(),
        new OpenSearchHttp.Settings(
            username,
            password,
            apiKey,
            truststorePath,
            truststorePassword,
            p.opensearch().searchTimeout()));
  }

  @Bean
  OpenSearchIndexInitializer jobDiscoveryIndexInitializer(
      OpenSearchHttp http, JobDiscoveryProperties p) {
    return new OpenSearchIndexInitializer(http, p.opensearch().initFatal());
  }

  @Bean
  OpenSearchHealthIndicator jobDiscoveryOpenSearchHealth(OpenSearchHttp http) {
    return new OpenSearchHealthIndicator(http);
  }

  @Bean
  JobListingIndex jobDiscoveryListingIndex(OpenSearchHttp http) {
    return new OpenSearchJobListingIndex(http);
  }

  @Bean
  OpenSearchSavedSearchQueryIndex jobDiscoveryRawQueryIndex(OpenSearchHttp http) {
    return new OpenSearchSavedSearchQueryIndex(http);
  }

  @Bean
  @Primary
  SavedSearchQueryIndex jobDiscoveryQueryIndex(
      OpenSearchSavedSearchQueryIndex raw, SavedSearchRepository searches) {
    return new AfterCommitSavedSearchQueryIndex(raw, searches);
  }

  @Bean
  JobDiscoverySettings jobDiscoverySettings(JobDiscoveryProperties p) {
    return new JobDiscoverySettings(
        p.search().topN(), p.search().maxPageSize(), p.filterCache().ttl(), p.alerts().maxPerJob());
  }

  @Bean
  JobDiscoveryDependencies jobDiscoveryDependencies(
      InterestedListRepository interestedLists,
      SavedSearchRepository savedSearches,
      SeekerAlertStateRepository alertStates,
      SavedSearchMatchRepository savedSearchMatches,
      PurgedSeekerRepository purgedSeekers,
      JobListingIndex listings,
      SavedSearchQueryIndex savedSearchIndex,
      MatchingQueryPort matching,
      QueryUnderstandingPort queryUnderstanding,
      JobPostingReaderPort postings,
      EmployerPublicProfilePort employers,
      TaxonomyPort taxonomy,
      FeaturedJobsPort featured,
      LogoUrlPort logos,
      SeekerLock seekerLock,
      JobDiscoverySettings settings,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers) {
    return new JobDiscoveryDependencies(
        interestedLists,
        savedSearches,
        alertStates,
        savedSearchMatches,
        purgedSeekers,
        listings,
        savedSearchIndex,
        matching,
        queryUnderstanding,
        postings,
        employers,
        taxonomy,
        featured,
        logos,
        seekerLock,
        settings,
        clock,
        ids,
        publishers.forModule(JobDiscoveryModule.ID));
  }

  @Bean
  HandlerSet jobDiscoveryHandlers(JobDiscoveryDependencies deps) {
    return JobDiscoveryApplicationModule.handlers(deps);
  }

  @Bean
  SavedSearchIndexReconciler jobDiscoveryIndexReconciler(
      SavedSearchRepository searches,
      OpenSearchSavedSearchQueryIndex raw,
      JobDiscoveryProperties p,
      Clock clock) {
    PercolatorSync sync = new PercolatorSync(raw, new JobSearchQueryBuilder(clock));
    return new SavedSearchIndexReconciler(searches, raw, sync, p.indexReconciler().interval()) {
      @Override
      public synchronized void start() {
        if (p.indexReconciler().enabled()) {
          super.start();
        }
      }
    };
  }
}
