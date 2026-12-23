package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.time.Duration;
import org.jobsite.buildingblocks.infrastructure.messaging.ExecutionScope;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.cvjobanalysis.contracts.api.QueryUnderstanding;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.jobdiscovery.domain.port.EmployerPublicProfilePort;
import org.jobsite.jobdiscovery.domain.port.FeaturedJobsPort;
import org.jobsite.jobdiscovery.domain.port.JobPostingReaderPort;
import org.jobsite.jobdiscovery.domain.port.LogoUrlPort;
import org.jobsite.jobdiscovery.domain.port.MatchingQueryPort;
import org.jobsite.jobdiscovery.domain.port.QueryUnderstandingPort;
import org.jobsite.jobdiscovery.domain.port.TaxonomyPort;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The adapters onto the BC-02, 03, 05, 06, 07, 09 and 11 public APIs (the only place that names
 * their contracts, R10). Upstream beans are resolved at call time, never while the context is
 * built. The two budgets default to 800 ms (BC-11) and 500 ms (BC-09), INV-BC12-11.
 */
@Configuration(proxyBeanMethods = false)
public class UpstreamAdaptersConfiguration {

  @Bean(destroyMethod = "close")
  BoundedCalls jobDiscoveryBoundedCalls(
      ObjectProvider<ExecutionScope> scope,
      @Value("${jobsite.job-discovery.sync.pool-size:8}") int poolSize) {
    return new BoundedCalls(poolSize, "job-discovery-upstream", scope.getIfAvailable());
  }

  @Bean
  JobPostingReaderPort jobDiscoveryPostings(ObjectProvider<JobPostingReader> upstream) {
    return new JobPostingReaderAdapter(upstream);
  }

  @Bean
  EmployerPublicProfilePort jobDiscoveryEmployers(
      ObjectProvider<EmployerPublicProfileReader> upstream) {
    return new EmployerPublicProfileAdapter(upstream);
  }

  @Bean
  TaxonomyPort jobDiscoveryTaxonomy(ObjectProvider<TaxonomyReader> upstream) {
    return new TaxonomyAdapter(upstream);
  }

  @Bean
  FeaturedJobsPort jobDiscoveryFeatured(ObjectProvider<ContentQueries> upstream) {
    return new FeaturedJobsAdapter(upstream);
  }

  @Bean
  LogoUrlPort jobDiscoveryLogos(ObjectProvider<DocumentStore> upstream) {
    return new LogoUrlAdapter(upstream);
  }

  @Bean
  MatchingQueryPort jobDiscoveryMatching(
      ObjectProvider<RankedResultsReader> upstream,
      BoundedCalls calls,
      @Value("${jobsite.job-discovery.matching.timeout:PT0.8S}") Duration timeout) {
    return new MatchingQueryAdapter(upstream, calls, timeout);
  }

  @Bean
  QueryUnderstandingPort jobDiscoveryQueryUnderstanding(
      ObjectProvider<QueryUnderstanding> upstream,
      BoundedCalls calls,
      @Value("${jobsite.job-discovery.query-understanding.timeout:PT0.5S}") Duration timeout) {
    return new QueryUnderstandingAdapter(upstream, calls, timeout);
  }
}
