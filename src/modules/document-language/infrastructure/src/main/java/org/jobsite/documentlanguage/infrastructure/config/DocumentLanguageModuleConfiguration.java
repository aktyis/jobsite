package org.jobsite.documentlanguage.infrastructure.config;

import jakarta.persistence.EntityManagerFactory;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Arrays;
import java.util.Map;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.documentlanguage.application.DocumentLanguageApplicationModule;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.TextExtractor;
import org.jobsite.documentlanguage.contracts.api.Translator;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.jobsite.documentlanguage.domain.policy.UploadPolicyCatalog;
import org.jobsite.documentlanguage.domain.policy.UploadPolicyOverride;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.jobsite.documentlanguage.domain.port.ContentTypeDetector;
import org.jobsite.documentlanguage.domain.port.MachineTranslationEngine;
import org.jobsite.documentlanguage.domain.port.PublicUrlBuilder;
import org.jobsite.documentlanguage.domain.port.SignedUrlIssuer;
import org.jobsite.documentlanguage.domain.port.TextExtractionEngine;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;
import org.jobsite.documentlanguage.infrastructure.adapter.AppPublicUrlBuilder;
import org.jobsite.documentlanguage.infrastructure.adapter.BoundedExtractionEngine;
import org.jobsite.documentlanguage.infrastructure.adapter.FileSystemBlobStorage;
import org.jobsite.documentlanguage.infrastructure.adapter.HmacSignedUrlIssuer;
import org.jobsite.documentlanguage.infrastructure.adapter.PassThroughTranslationEngine;
import org.jobsite.documentlanguage.infrastructure.adapter.RollbackCompensatingBlobStorage;
import org.jobsite.documentlanguage.infrastructure.adapter.S3BlobStorage;
import org.jobsite.documentlanguage.infrastructure.adapter.S3PresignedUrlIssuer;
import org.jobsite.documentlanguage.infrastructure.adapter.TesseractAvailability;
import org.jobsite.documentlanguage.infrastructure.adapter.TikaContentTypeDetector;
import org.jobsite.documentlanguage.infrastructure.adapter.TikaTesseractExtractionEngine;
import org.jobsite.documentlanguage.infrastructure.persistence.JpaStoredDocumentRepository;
import org.jobsite.documentlanguage.infrastructure.persistence.StoredDocumentJpaEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.util.unit.DataSize;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Spring wiring of BC-03 (Foundations §3.1, §5.8): module descriptor, JPA entity, adapters selected
 * by {@code jobsite.adapters.*} (plan rule 5), the {@link HandlerSet} and the public API beans
 * {@link DocumentStore}, {@link TextExtractor}, {@link Translator} over the buses (K-47).
 */
@Configuration(proxyBeanMethods = false)
@EntityScan(basePackageClasses = StoredDocumentJpaEntity.class)
@EnableConfigurationProperties(DocumentLanguageProperties.class)
@Import({
  DocumentLanguageModuleConfiguration.FileSystemStorage.class,
  DocumentLanguageModuleConfiguration.S3Storage.class
})
public class DocumentLanguageModuleConfiguration {

  private static final Logger LOG =
      LoggerFactory.getLogger(DocumentLanguageModuleConfiguration.class);

  @Bean
  ModuleDescriptor documentLanguageModule() {
    return ModuleDescriptor.of(DocumentLanguageModule.ID);
  }

  @Bean
  StoredDocumentRepository documentLanguageStoredDocumentRepository(EntityManagerFactory emf) {
    return new JpaStoredDocumentRepository(emf);
  }

  @Bean
  ContentTypeDetector documentLanguageContentTypeDetector() {
    return new TikaContentTypeDetector();
  }

  /** {@code tika-tesseract} (default) falls back to {@code tika} when Tesseract is missing. */
  @Bean(destroyMethod = "close")
  BoundedExtractionEngine documentLanguageTextExtractionEngine(
      @Value("${jobsite.adapters.text-extraction:tika-tesseract}") String adapter,
      DocumentLanguageProperties properties) {
    boolean ocr =
        switch (adapter) {
          case "tika" -> false;
          case "tika-tesseract" -> {
            boolean available =
                TesseractAvailability.available(
                    Arrays.asList(properties.ocrLanguages().split("\\+")));
            if (!available) {
              LOG.warn(
                  "tesseract with {} not found: text extraction falls back to 'tika' (no OCR)",
                  properties.ocrLanguages());
            }
            yield available;
          }
          default ->
              throw new IllegalStateException(
                  "jobsite.adapters.text-extraction must be tika or tika-tesseract, was "
                      + adapter);
        };
    DocumentLanguageProperties.Extraction limits = properties.extraction();
    return new BoundedExtractionEngine(
        new TikaTesseractExtractionEngine(
            ocr, properties.ocrLanguages(), limits.ocrMaxPages(), limits.ocrTimeout()),
        limits.budget(),
        limits.threads(),
        limits.queueCapacity());
  }

  @Bean
  MachineTranslationEngine documentLanguageTranslationEngine(
      @Value("${jobsite.adapters.machine-translation:stub}") String adapter) {
    if (!"stub".equals(adapter)) {
      throw new IllegalStateException(
          "jobsite.adapters.machine-translation must be stub in Phase 1, was " + adapter);
    }
    return new PassThroughTranslationEngine();
  }

  @Bean
  PublicUrlBuilder documentLanguagePublicUrlBuilder(DocumentLanguageProperties properties) {
    return new AppPublicUrlBuilder(properties.publicBaseUrl());
  }

  @Bean
  DocumentLanguageDependencies documentLanguageDependencies(
      StoredDocumentRepository documents,
      BlobStorage blobStorage,
      ContentTypeDetector detector,
      TextExtractionEngine extraction,
      MachineTranslationEngine translation,
      SignedUrlIssuer signedUrls,
      PublicUrlBuilder publicUrls,
      DocumentLanguageProperties properties,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers,
      @Value("${spring.servlet.multipart.max-file-size:1MB}") DataSize multipartMaxFileSize) {
    Map<DocumentPurpose, UploadPolicyOverride> overrides = properties.overrides();
    overrides.forEach((purpose, o) -> {
      if (o.maxSizeBytes() != null && o.maxSizeBytes() > multipartMaxFileSize.toBytes()) {
        throw new IllegalStateException(
            "upload policy override for "
                + purpose
                + ": maxSizeBytes exceeds spring.servlet.multipart.max-file-size");
      }
    });
    return new DocumentLanguageDependencies(
        documents,
        new RollbackCompensatingBlobStorage(blobStorage),
        detector,
        extraction,
        translation,
        signedUrls,
        publicUrls,
        UploadPolicyCatalog.defaults().withOverrides(overrides),
        clock,
        ids,
        publishers.forModule(DocumentLanguageModule.ID));
  }

  @Bean
  HandlerSet documentLanguageHandlers(DocumentLanguageDependencies deps) {
    return DocumentLanguageApplicationModule.handlers(deps);
  }

  @Bean
  DocumentStore documentStore(CommandBus commands, QueryBus queries) {
    return DocumentLanguageApplicationModule.documentStore(commands, queries);
  }

  @Bean
  TextExtractor textExtractor(CommandBus commands) {
    return DocumentLanguageApplicationModule.textExtractor(commands);
  }

  @Bean
  Translator translator(CommandBus commands) {
    return DocumentLanguageApplicationModule.translator(commands);
  }

  /** Phase 1 default: local file store + HMAC signed URLs (Foundations §7.3). */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnProperty(
      name = "jobsite.adapters.blob-storage",
      havingValue = "filesystem",
      matchIfMissing = true)
  static class FileSystemStorage {

    @Bean
    BlobStorage documentLanguageBlobStorage(
        @Value("${jobsite.storage.root:./data/documents}") String root) {
      return new FileSystemBlobStorage(Path.of(root));
    }

    @Bean
    SignedUrlIssuer documentLanguageSignedUrlIssuer(DocumentLanguageProperties properties) {
      return new HmacSignedUrlIssuer(
          properties.signedUrl().hmacSecret(), properties.publicBaseUrl());
    }
  }

  /** S3 / MinIO (Q-BC03-PL-03): SSE on every put, presigned URLs. */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnProperty(name = "jobsite.adapters.blob-storage", havingValue = "s3")
  static class S3Storage {

    @Bean(destroyMethod = "close")
    S3Client documentLanguageS3Client(DocumentLanguageProperties properties) {
      DocumentLanguageProperties.S3 s3 = properties.s3();
      var builder =
          S3Client.builder()
              .region(Region.of(s3.region()))
              .credentialsProvider(credentials(s3))
              .serviceConfiguration(
                  S3Configuration.builder().pathStyleAccessEnabled(s3.endpoint() != null).build());
      if (s3.endpoint() != null) {
        builder.endpointOverride(URI.create(s3.endpoint()));
      }
      return builder.build();
    }

    @Bean(destroyMethod = "close")
    S3Presigner documentLanguageS3Presigner(DocumentLanguageProperties properties) {
      DocumentLanguageProperties.S3 s3 = properties.s3();
      var builder =
          S3Presigner.builder()
              .region(Region.of(s3.region()))
              .credentialsProvider(credentials(s3))
              .serviceConfiguration(
                  S3Configuration.builder().pathStyleAccessEnabled(s3.endpoint() != null).build());
      if (s3.endpoint() != null) {
        builder.endpointOverride(URI.create(s3.endpoint()));
      }
      return builder.build();
    }

    @Bean
    BlobStorage documentLanguageBlobStorage(
        S3Client client, DocumentLanguageProperties properties) {
      S3BlobStorage storage = new S3BlobStorage(client, properties.s3().bucket());
      storage.verifyBucket();
      return storage;
    }

    @Bean
    SignedUrlIssuer documentLanguageSignedUrlIssuer(
        S3Presigner presigner, DocumentLanguageProperties properties) {
      return new S3PresignedUrlIssuer(presigner, properties.s3().bucket());
    }

    private static AwsCredentialsProvider credentials(DocumentLanguageProperties.S3 s3) {
      if (s3.accessKey() != null && s3.secretKey() != null) {
        return StaticCredentialsProvider.create(
            AwsBasicCredentials.create(s3.accessKey(), s3.secretKey()));
      }
      return DefaultCredentialsProvider.builder().build();
    }
  }
}
