package org.jobsite.documentlanguage.domain.policy;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.jobsite.documentlanguage.domain.model.UploadPolicy;

/**
 * The single source of upload limits (package §5.3, §7; G-XQ-21, XR-33): the §5.3 defaults,
 * optionally overridden per purpose by application properties.
 */
public final class UploadPolicyCatalog {

  public static final long MB = 1024L * 1024L;

  static final String PDF = "application/pdf";
  static final String DOCX =
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
  static final String TXT = "text/plain";
  static final String PNG = "image/png";
  static final String JPEG = "image/jpeg";

  /**
   * Types an override may allow at all (code review S3): never an active type (html/svg/xml/js).
   */
  static final List<String> SAFE_TYPES = List.of(PDF, DOCX, TXT, PNG, JPEG);

  /** Types an override may allow for publicly served (inline) purposes. */
  static final List<String> SAFE_INLINE_TYPES = List.of(PNG, JPEG);

  /** Upper bound of any size override: the upload is read into one array (+1 byte look-ahead). */
  public static final long MAX_SIZE_LIMIT = Integer.MAX_VALUE - 1L;

  private final Map<DocumentPurpose, UploadPolicy> policies;

  private UploadPolicyCatalog(Map<DocumentPurpose, UploadPolicy> policies) {
    this.policies = Collections.unmodifiableMap(new EnumMap<>(policies));
  }

  /** The §5.3 values. */
  public static UploadPolicyCatalog defaults() {
    Map<DocumentPurpose, UploadPolicy> p = new EnumMap<>(DocumentPurpose.class);
    p.put(
        DocumentPurpose.CV,
        new UploadPolicy(
            DocumentPurpose.CV,
            List.of(PDF, DOCX, TXT),
            List.of("pdf", "docx", "txt"),
            5 * MB,
            null));
    p.put(
        DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
        new UploadPolicy(
            DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
            List.of(PDF, JPEG, PNG),
            List.of("pdf", "jpg", "jpeg", "png"),
            5 * MB,
            null));
    p.put(
        DocumentPurpose.COMPANY_DOCUMENT,
        new UploadPolicy(
            DocumentPurpose.COMPANY_DOCUMENT,
            List.of(PDF, JPEG, PNG),
            List.of("pdf", "jpg", "jpeg", "png"),
            5 * MB,
            null));
    p.put(
        DocumentPurpose.COMPANY_LOGO,
        new UploadPolicy(
            DocumentPurpose.COMPANY_LOGO,
            List.of(PNG, JPEG),
            List.of("png", "jpg", "jpeg"),
            2 * MB,
            null));
    p.put(
        DocumentPurpose.COMPANY_IMAGE,
        new UploadPolicy(
            DocumentPurpose.COMPANY_IMAGE,
            List.of(PNG, JPEG),
            List.of("png", "jpg", "jpeg"),
            2 * MB,
            10));
    return new UploadPolicyCatalog(p);
  }

  /**
   * This catalog with the given per-purpose overrides applied (absent fields keep the value).
   * Overrides are validated (code review S3): content types must come from {@link #SAFE_TYPES};
   * public purposes ({@link PublicAccessPolicy}) allow only PNG and JPEG because they are served
   * inline; sizes must not exceed {@link #MAX_SIZE_LIMIT}. A violation fails startup.
   *
   * @throws IllegalArgumentException for an unsafe override
   */
  public UploadPolicyCatalog withOverrides(Map<DocumentPurpose, UploadPolicyOverride> overrides) {
    Objects.requireNonNull(overrides, "overrides");
    Map<DocumentPurpose, UploadPolicy> p = new EnumMap<>(policies);
    overrides.forEach((purpose, o) -> {
      validate(purpose, o);
      UploadPolicy base = p.get(purpose);
      p.put(
          purpose,
          new UploadPolicy(
              purpose,
              o.allowedContentTypes() != null
                  ? o.allowedContentTypes()
                  : base.allowedContentTypes(),
              o.allowedExtensions() != null ? o.allowedExtensions() : base.allowedExtensions(),
              o.maxSizeBytes() != null ? o.maxSizeBytes() : base.maxSizeBytes(),
              o.maxFilesPerOwner() != null ? o.maxFilesPerOwner() : base.maxFilesPerOwner()));
    });
    return new UploadPolicyCatalog(p);
  }

  private static void validate(DocumentPurpose purpose, UploadPolicyOverride o) {
    if (o.allowedContentTypes() != null) {
      List<String> allowed =
          PublicAccessPolicy.mayBePublic(purpose) ? SAFE_INLINE_TYPES : SAFE_TYPES;
      for (String type : o.allowedContentTypes()) {
        if (type == null || !allowed.contains(UploadPolicy.baseType(type))) {
          throw new IllegalArgumentException(
              "upload policy override for "
                  + purpose
                  + ": content type "
                  + type
                  + " is not allowed; allowed: "
                  + allowed);
        }
      }
    }
    if (o.maxSizeBytes() != null && o.maxSizeBytes() > MAX_SIZE_LIMIT) {
      throw new IllegalArgumentException(
          "upload policy override for " + purpose + ": maxSizeBytes exceeds " + MAX_SIZE_LIMIT);
    }
  }

  public UploadPolicy forPurpose(DocumentPurpose purpose) {
    return policies.get(Objects.requireNonNull(purpose, "purpose"));
  }

  /** All policies in purpose order. */
  public List<UploadPolicy> all() {
    return List.copyOf(policies.values());
  }
}
