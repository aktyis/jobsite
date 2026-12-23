package org.jobsite.documentlanguage.infrastructure.config;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.jobsite.documentlanguage.domain.policy.UploadPolicyOverride;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * {@code jobsite.document-language.*} (plan rule 5, seam TS-10).
 *
 * @param publicBaseUrl base of public and HMAC-signed URLs
 * @param signedUrl HMAC settings (filesystem adapter)
 * @param s3 S3/MinIO settings (s3 adapter)
 * @param ocrLanguages Tesseract languages
 * @param uploadPolicies per-purpose overrides of the §5.3 defaults, keyed by purpose
 * @param extraction bounds of text extraction (P3-BC03-B1)
 */
@ConfigurationProperties("jobsite.document-language")
public record DocumentLanguageProperties(
    String publicBaseUrl,
    SignedUrl signedUrl,
    S3 s3,
    String ocrLanguages,
    Map<String, PolicyOverride> uploadPolicies,
    Extraction extraction) {

  public DocumentLanguageProperties {
    publicBaseUrl = publicBaseUrl == null ? "http://localhost:8080" : publicBaseUrl;
    signedUrl = signedUrl == null ? new SignedUrl(null) : signedUrl;
    s3 = s3 == null ? new S3(null, null, null, null, null) : s3;
    ocrLanguages = ocrLanguages == null ? "ara+eng" : ocrLanguages;
    uploadPolicies = uploadPolicies == null ? Map.of() : Map.copyOf(uploadPolicies);
    extraction = extraction == null ? new Extraction(null, null, null, null, null) : extraction;
  }

  /**
   * Extraction bounds (P3-BC03-B1): extraction runs inside the bus transaction, so it is capped.
   *
   * @param ocrMaxPages PDFs with more pages are never OCRed (default 10)
   * @param ocrTimeout per Tesseract call (default 30 s)
   * @param budget wall-clock budget of one {@code extract} (default 60 s)
   * @param threads extraction pool size (default 2)
   * @param queueCapacity waiting extractions before rejection (default 8)
   */
  public record Extraction(
      Integer ocrMaxPages,
      java.time.Duration ocrTimeout,
      java.time.Duration budget,
      Integer threads,
      Integer queueCapacity) {

    public Extraction {
      ocrMaxPages = ocrMaxPages == null ? 10 : ocrMaxPages;
      ocrTimeout = ocrTimeout == null ? java.time.Duration.ofSeconds(30) : ocrTimeout;
      budget = budget == null ? java.time.Duration.ofSeconds(60) : budget;
      threads = threads == null ? 2 : threads;
      queueCapacity = queueCapacity == null ? 8 : queueCapacity;
    }
  }

  /**
   * @param hmacSecret secret of {@code HmacSignedUrlIssuer}
   */
  public record SignedUrl(String hmacSecret) {}

  /** S3 client settings; {@code bucket} defaults to {@code jobsite-documents}. */
  public record S3(
      String endpoint, String region, String bucket, String accessKey, String secretKey) {

    public S3 {
      region = region == null ? "us-east-1" : region;
      bucket = bucket == null ? "jobsite-documents" : bucket;
    }
  }

  /** One purpose's override; absent fields keep the default. */
  public record PolicyOverride(
      List<String> allowedContentTypes,
      List<String> allowedExtensions,
      DataSize maxSizeBytes,
      Integer maxFilesPerOwner) {}

  /** The overrides keyed by domain purpose ({@code cv}, {@code company-image}, … accepted). */
  public Map<DocumentPurpose, UploadPolicyOverride> overrides() {
    java.util.EnumMap<DocumentPurpose, UploadPolicyOverride> out =
        new java.util.EnumMap<>(DocumentPurpose.class);
    uploadPolicies.forEach((key, o) ->
        out.put(
            DocumentPurpose.valueOf(key.trim().replace('-', '_').toUpperCase(Locale.ROOT)),
            new UploadPolicyOverride(
                o.allowedContentTypes(),
                o.allowedExtensions(),
                o.maxSizeBytes() == null ? null : o.maxSizeBytes().toBytes(),
                o.maxFilesPerOwner())));
    return out;
  }
}
