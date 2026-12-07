package org.jobsite.documentlanguage.domain.model;

import java.util.Collection;
import org.jobsite.buildingblocks.domain.Error;

/**
 * Error catalogue of BC-03 (package §10, §12; kinds per Q-BC03-PL-01). Messages never contain file
 * names, file content or extracted text (INV-BC03-08).
 */
public final class DocumentLanguageErrors {

  public static final String UNSUPPORTED_FORMAT = "DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT";
  public static final String FILE_TOO_LARGE = "DOCUMENT_LANGUAGE_FILE_TOO_LARGE";
  public static final String EMPTY_FILE = "DOCUMENT_LANGUAGE_EMPTY_FILE";
  public static final String STORAGE_UNAVAILABLE = "DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE";
  public static final String NOT_FOUND = "DOCUMENT_LANGUAGE_NOT_FOUND";
  public static final String NOT_PUBLIC = "DOCUMENT_LANGUAGE_NOT_PUBLIC";
  public static final String EXTRACTION_FAILED = "DOCUMENT_LANGUAGE_EXTRACTION_FAILED";
  public static final String TEXT_TOO_LONG = "DOCUMENT_LANGUAGE_TEXT_TOO_LONG";
  public static final String SAME_LANGUAGE = "DOCUMENT_LANGUAGE_SAME_LANGUAGE";
  public static final String SIGNED_URL_INVALID = "DOCUMENT_LANGUAGE_SIGNED_URL_INVALID";
  public static final String SIGNED_URL_EXPIRED = "DOCUMENT_LANGUAGE_SIGNED_URL_EXPIRED";
  public static final String UNKNOWN_PURPOSE = "DOCUMENT_LANGUAGE_UNKNOWN_PURPOSE";

  private DocumentLanguageErrors() {}

  /** The detected type is not allowed; the message lists the allowed types (US-09 AC2). */
  public static Error unsupportedFormat(Collection<String> allowedTypes) {
    return Error.validation(
        UNSUPPORTED_FORMAT,
        "The file type is not supported. Allowed types: " + String.join(", ", allowedTypes) + ".");
  }

  /** The file is larger than the purpose allows; the message names the limit (US-09 AC2). */
  public static Error fileTooLarge(long maxSizeBytes) {
    return Error.validation(
        FILE_TOO_LARGE, "The file is too large. Maximum size: " + maxSizeBytes + " bytes.");
  }

  public static Error emptyFile() {
    return Error.validation(EMPTY_FILE, "The file is empty.");
  }

  /** Blob storage failed; kind UNAVAILABLE so that the inbox retries a purge (KF-2). */
  public static Error storageUnavailable() {
    return Error.unavailable(STORAGE_UNAVAILABLE, "The document storage is not available.");
  }

  public static Error notFound() {
    return Error.notFound(NOT_FOUND, "The document does not exist.");
  }

  public static Error notPublic() {
    return Error.forbidden(NOT_PUBLIC, "The document is not publicly readable.");
  }

  public static Error extractionFailed() {
    return Error.validation(EXTRACTION_FAILED, "No text could be extracted from the document.");
  }

  public static Error textTooLong(int maxChars) {
    return Error.validation(
        TEXT_TOO_LONG, "The text is too long. Maximum length: " + maxChars + " characters.");
  }

  public static Error sameLanguage() {
    return Error.validation(SAME_LANGUAGE, "Source and target language must differ.");
  }

  public static Error signedUrlInvalid() {
    return Error.forbidden(SIGNED_URL_INVALID, "The document link is not valid.");
  }

  /** Kind FORBIDDEN for non-REST callers; the DLS controller answers 410 (Q-BC03-PL-02). */
  public static Error signedUrlExpired() {
    return Error.forbidden(SIGNED_URL_EXPIRED, "The document link has expired.");
  }

  public static Error unknownPurpose() {
    return Error.notFound(UNKNOWN_PURPOSE, "Unknown document purpose.");
  }
}
