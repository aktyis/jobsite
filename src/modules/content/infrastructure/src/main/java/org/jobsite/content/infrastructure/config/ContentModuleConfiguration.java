package org.jobsite.content.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.content.application.ContentApplicationModule;
import org.jobsite.content.application.ContentCache;
import org.jobsite.content.application.ContentDependencies;
import org.jobsite.content.application.ContentSettings;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.content.domain.port.ContentReader;
import org.jobsite.content.domain.port.RichTextSanitizer;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;
import org.jobsite.content.infrastructure.adapter.CaffeineContentCache;
import org.jobsite.content.infrastructure.adapter.FixtureContentReader;
import org.jobsite.content.infrastructure.adapter.HeadlessCmsContentReader;
import org.jobsite.content.infrastructure.adapter.OwaspRichTextSanitizer;
import org.jobsite.content.infrastructure.persistence.HelpFeedbackJpaEntity;
import org.jobsite.content.infrastructure.persistence.JpaHelpFeedbackRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring wiring of BC-06 (Foundations §3.1, §5.8): module descriptor (Flyway {@code
 * db/migration/content}), the JPA feedback store, the content reader selected by {@code
 * jobsite.adapters.content-reader=stub|cms} (default stub, Q-BC06-PL-02), the Caffeine cache store,
 * the OWASP sanitizer, the {@link HandlerSet} and the exported {@link ContentQueries}.
 */
@Configuration(proxyBeanMethods = false)
@EntityScan(basePackageClasses = HelpFeedbackJpaEntity.class)
@EnableConfigurationProperties(ContentProperties.class)
public class ContentModuleConfiguration {

  private static final long CACHE_MAX_ENTRIES = 10_000;

  @Bean
  ModuleDescriptor contentModule() {
    return ModuleDescriptor.of(ContentModule.ID);
  }

  @Bean
  HelpFeedbackRepository contentHelpFeedbackRepository(EntityManagerFactory emf) {
    return new JpaHelpFeedbackRepository(emf);
  }

  @Bean
  ContentCache contentCache(ContentProperties properties) {
    return new CaffeineContentCache(
        properties.cacheTtl().plus(properties.cacheMaxStale()), CACHE_MAX_ENTRIES);
  }

  @Bean
  RichTextSanitizer contentRichTextSanitizer(ContentProperties properties) {
    return new OwaspRichTextSanitizer(properties.embedAllowedHosts());
  }

  @Bean
  ContentReader contentReader(
      @Value("${jobsite.adapters.content-reader:stub}") String adapter,
      ContentProperties properties,
      ObjectMapper objectMapper) {
    return switch (adapter) {
      case "stub" -> new FixtureContentReader(objectMapper);
      case "cms" ->
          new HeadlessCmsContentReader(
              properties.cms().baseUrl(),
              properties.cms().apiToken(),
              properties.cms().connectTimeout(),
              properties.cms().readTimeout(),
              objectMapper);
      default ->
          throw new IllegalStateException(
              "jobsite.adapters.content-reader must be stub or cms, was " + adapter);
    };
  }

  @Bean
  ContentDependencies contentDependencies(
      ContentReader reader,
      HelpFeedbackRepository helpFeedback,
      ContentCache cache,
      RichTextSanitizer sanitizer,
      ContentProperties properties,
      Clock clock,
      IdGenerator ids) {
    return new ContentDependencies(
        reader,
        helpFeedback,
        cache,
        sanitizer,
        new ContentSettings(
            properties.publicBaseUrl(),
            properties.cacheTtl(),
            properties.cacheMaxStale(),
            properties.featuredJobs().max(),
            properties.embedAllowedHosts()),
        clock,
        ids);
  }

  @Bean
  HandlerSet contentHandlers(ContentDependencies deps) {
    return ContentApplicationModule.handlers(deps);
  }

  @Bean
  ContentQueries contentQueries(QueryBus queries) {
    return ContentApplicationModule.contentQueries(queries);
  }
}
