package org.jobsite.cvjobanalysis.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.cvjobanalysis.application.CvJobAnalysisApplicationModule;
import org.jobsite.cvjobanalysis.application.CvJobAnalysisDependencies;
import org.jobsite.cvjobanalysis.application.CvJobAnalysisSettings;
import org.jobsite.cvjobanalysis.application.process.ReNormalizationWorker;
import org.jobsite.cvjobanalysis.contracts.api.MatchingProfileReader;
import org.jobsite.cvjobanalysis.contracts.api.ParsedResumeReader;
import org.jobsite.cvjobanalysis.contracts.api.QueryUnderstanding;
import org.jobsite.cvjobanalysis.domain.port.AnalysisSettingsStore;
import org.jobsite.cvjobanalysis.domain.port.JobPostingReader;
import org.jobsite.cvjobanalysis.domain.port.LanguageModel;
import org.jobsite.cvjobanalysis.domain.port.SeekerLock;
import org.jobsite.cvjobanalysis.domain.port.SeekerProfileReader;
import org.jobsite.cvjobanalysis.domain.port.TaxonomyReader;
import org.jobsite.cvjobanalysis.domain.port.TextExtractor;
import org.jobsite.cvjobanalysis.domain.port.Translator;
import org.jobsite.cvjobanalysis.domain.repository.JobAnalysisRepository;
import org.jobsite.cvjobanalysis.domain.repository.ParsedResumeRepository;
import org.jobsite.cvjobanalysis.domain.repository.PurgedSeekerRepository;
import org.jobsite.cvjobanalysis.domain.repository.ReNormalizationTaskRepository;
import org.jobsite.cvjobanalysis.domain.repository.SeekerAnalysisRepository;
import org.jobsite.cvjobanalysis.domain.service.TextSimilarity;
import org.jobsite.cvjobanalysis.infrastructure.adapter.JobPostingReaderAdapter;
import org.jobsite.cvjobanalysis.infrastructure.adapter.MatchingProfileReaderFacade;
import org.jobsite.cvjobanalysis.infrastructure.adapter.ParsedResumeReaderFacade;
import org.jobsite.cvjobanalysis.infrastructure.adapter.QueryUnderstandingFacade;
import org.jobsite.cvjobanalysis.infrastructure.adapter.RuleBasedLanguageModel;
import org.jobsite.cvjobanalysis.infrastructure.adapter.SeekerProfileReaderAdapter;
import org.jobsite.cvjobanalysis.infrastructure.adapter.TaxonomyReaderAdapter;
import org.jobsite.cvjobanalysis.infrastructure.adapter.TextExtractorAdapter;
import org.jobsite.cvjobanalysis.infrastructure.adapter.TimeBoundedTranslator;
import org.jobsite.cvjobanalysis.infrastructure.adapter.TranslatorAdapter;
import org.jobsite.cvjobanalysis.infrastructure.messaging.ReNormalizationScheduler;
import org.jobsite.cvjobanalysis.infrastructure.persistence.JdbcAnalysisSettingsStore;
import org.jobsite.cvjobanalysis.infrastructure.persistence.JdbcJobAnalysisRepository;
import org.jobsite.cvjobanalysis.infrastructure.persistence.JdbcParsedResumeRepository;
import org.jobsite.cvjobanalysis.infrastructure.persistence.JdbcPurgedSeekerRepository;
import org.jobsite.cvjobanalysis.infrastructure.persistence.JdbcReNormalizationTaskRepository;
import org.jobsite.cvjobanalysis.infrastructure.persistence.JdbcSeekerAnalysisRepository;
import org.jobsite.cvjobanalysis.infrastructure.persistence.JdbcSeekerLock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Spring wiring of BC-09: module descriptor (Flyway schema cv_job_analysis), JDBC repositories,
 * adapters onto BC-02, BC-03, BC-04 and BC-07 (resolved lazily at call time), the handler set, the
 * three contracts.api facades, the re-normalization worker and its scheduler. No bean calls a bus
 * in its constructor.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CvJobAnalysisProperties.class)
public class CvJobAnalysisModuleConfiguration {

  @Bean
  ModuleDescriptor cvJobAnalysisModule() {
    return ModuleDescriptor.of(CvJobAnalysisModule.ID);
  }

  @Bean
  ParsedResumeRepository cvJobAnalysisParsedResumeRepository(JdbcClient jdbc) {
    return new JdbcParsedResumeRepository(jdbc);
  }

  @Bean
  SeekerAnalysisRepository cvJobAnalysisSeekerAnalysisRepository(
      JdbcClient jdbc, ObjectMapper mapper) {
    return new JdbcSeekerAnalysisRepository(jdbc, mapper);
  }

  @Bean
  JobAnalysisRepository cvJobAnalysisJobAnalysisRepository(JdbcClient jdbc, ObjectMapper mapper) {
    return new JdbcJobAnalysisRepository(jdbc, mapper);
  }

  @Bean
  ReNormalizationTaskRepository cvJobAnalysisTaskRepository(JdbcClient jdbc) {
    return new JdbcReNormalizationTaskRepository(jdbc);
  }

  @Bean
  PurgedSeekerRepository cvJobAnalysisPurgedSeekerRepository(JdbcClient jdbc) {
    return new JdbcPurgedSeekerRepository(jdbc);
  }

  @Bean
  SeekerLock cvJobAnalysisSeekerLock(JdbcClient jdbc) {
    return new JdbcSeekerLock(jdbc);
  }

  @Bean
  AnalysisSettingsStore cvJobAnalysisSettingsStore(JdbcClient jdbc, CvJobAnalysisProperties p) {
    return new JdbcAnalysisSettingsStore(jdbc, p.lowConfidenceThresholdDefault());
  }

  @Bean
  TextExtractor cvJobAnalysisTextExtractor(
      ObjectProvider<org.jobsite.documentlanguage.contracts.api.TextExtractor> upstream) {
    return new TextExtractorAdapter(upstream);
  }

  @Bean(destroyMethod = "close")
  Translator cvJobAnalysisTranslator(
      ObjectProvider<org.jobsite.documentlanguage.contracts.api.Translator> upstream,
      CvJobAnalysisProperties p) {
    return new TimeBoundedTranslator(
        new TranslatorAdapter(upstream), p.query().translatorTimeout());
  }

  @Bean
  LanguageModel cvJobAnalysisLanguageModel() {
    return new RuleBasedLanguageModel();
  }

  @Bean
  TaxonomyReader cvJobAnalysisTaxonomyReader(
      ObjectProvider<org.jobsite.taxonomy.contracts.api.TaxonomyReader> upstream) {
    return new TaxonomyReaderAdapter(upstream);
  }

  @Bean
  SeekerProfileReader cvJobAnalysisSeekerProfileReader(
      ObjectProvider<org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader> upstream) {
    return new SeekerProfileReaderAdapter(upstream);
  }

  @Bean
  JobPostingReader cvJobAnalysisJobPostingReader(
      ObjectProvider<org.jobsite.jobposting.contracts.api.JobPostingReader> upstream) {
    return new JobPostingReaderAdapter(upstream);
  }

  @Bean
  CvJobAnalysisDependencies cvJobAnalysisDependencies(
      ParsedResumeRepository parsedResumes,
      SeekerAnalysisRepository seekerAnalyses,
      JobAnalysisRepository jobAnalyses,
      ReNormalizationTaskRepository tasks,
      PurgedSeekerRepository purged,
      SeekerLock lock,
      AnalysisSettingsStore settings,
      TextExtractor extractor,
      Translator translator,
      LanguageModel languageModel,
      TaxonomyReader taxonomy,
      SeekerProfileReader seekerProfiles,
      JobPostingReader jobPostings,
      CvJobAnalysisProperties properties,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers) {
    return new CvJobAnalysisDependencies(
        parsedResumes,
        seekerAnalyses,
        jobAnalyses,
        tasks,
        purged,
        lock,
        settings,
        extractor,
        translator,
        languageModel,
        taxonomy,
        seekerProfiles,
        jobPostings,
        new TextSimilarity(),
        new CvJobAnalysisSettings(properties.renormalization().batch()),
        clock,
        ids,
        publishers.forModule(CvJobAnalysisModule.ID));
  }

  @Bean
  HandlerSet cvJobAnalysisHandlers(CvJobAnalysisDependencies deps) {
    return CvJobAnalysisApplicationModule.handlers(deps);
  }

  @Bean
  QueryUnderstanding cvJobAnalysisQueryUnderstanding(QueryBus queries) {
    return new QueryUnderstandingFacade(queries);
  }

  @Bean
  MatchingProfileReader cvJobAnalysisMatchingProfileReader(QueryBus queries) {
    return new MatchingProfileReaderFacade(queries);
  }

  @Bean
  ParsedResumeReader cvJobAnalysisParsedResumeReader(QueryBus queries) {
    return new ParsedResumeReaderFacade(queries);
  }

  @Bean
  ReNormalizationWorker cvJobAnalysisReNormalizationWorker(
      CvJobAnalysisDependencies deps, CommandBus commands) {
    return CvJobAnalysisApplicationModule.reNormalizationWorker(deps, commands);
  }

  @Bean
  ReNormalizationScheduler cvJobAnalysisReNormalizationScheduler(
      ReNormalizationWorker worker, CvJobAnalysisProperties p) {
    return new ReNormalizationScheduler(worker, p.renormalization().delay()) {
      @Override
      public synchronized void start() {
        if (p.renormalization().enabled()) {
          super.start();
        }
      }
    };
  }
}
