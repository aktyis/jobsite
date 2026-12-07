package org.jobsite.documentlanguage.domain.model;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * Allowed content types, maximum size and optional maximum number of files per owner for one
 * purpose (package §5.3, G-XQ-21). Content types are compared on their base type, case-insensitive.
 *
 * @param purpose the purpose
 * @param allowedContentTypes detected MIME types that may be stored (in display order)
 * @param allowedExtensions file extensions for display only
 * @param maxSizeBytes inclusive size limit
 * @param maxFilesPerOwner published limit enforced by the owner module; {@code null} = no limit
 */
public record UploadPolicy(
    DocumentPurpose purpose,
    List<String> allowedContentTypes,
    List<String> allowedExtensions,
    long maxSizeBytes,
    Integer maxFilesPerOwner)
    implements ValueObject {

  public UploadPolicy {
    Objects.requireNonNull(purpose, "purpose");
    allowedContentTypes = List.copyOf(allowedContentTypes);
    allowedExtensions = List.copyOf(allowedExtensions);
    if (allowedContentTypes.isEmpty()) {
      throw new IllegalArgumentException("an upload policy allows at least one content type");
    }
    if (maxSizeBytes <= 0) {
      throw new IllegalArgumentException("maxSizeBytes must be positive");
    }
    if (maxFilesPerOwner != null && maxFilesPerOwner <= 0) {
      throw new IllegalArgumentException("maxFilesPerOwner must be positive or null");
    }
  }

  /**
   * INV-BC03-01/02: the size must not exceed the maximum, then the detected type must be allowed.
   */
  public Result<Void> check(String detectedType, long sizeBytes) {
    Result<Void> size = checkSize(sizeBytes);
    if (size.isFailure()) {
      return size;
    }
    return allows(detectedType)
        ? Result.success()
        : Result.failure(DocumentLanguageErrors.unsupportedFormat(allowedContentTypes));
  }

  /** INV-BC03-02 alone (used before the bytes are read, and while streaming). */
  public Result<Void> checkSize(long sizeBytes) {
    return sizeBytes > maxSizeBytes
        ? Result.failure(DocumentLanguageErrors.fileTooLarge(maxSizeBytes))
        : Result.success();
  }

  /** Whether the detected type (parameters ignored) is one of the allowed types. */
  public boolean allows(String detectedType) {
    if (detectedType == null) {
      return false;
    }
    String base = baseType(detectedType);
    return allowedContentTypes.stream().anyMatch(t -> baseType(t).equals(base));
  }

  /** {@code "text/plain; charset=UTF-8"} becomes {@code "text/plain"}. */
  public static String baseType(String contentType) {
    int semicolon = contentType.indexOf(';');
    String base = semicolon < 0 ? contentType : contentType.substring(0, semicolon);
    return base.trim().toLowerCase(Locale.ROOT);
  }
}
