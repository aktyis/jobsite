package org.jobsite.documentlanguage.application.query;

import java.io.InputStream;
import java.util.Objects;

/**
 * Bytes of a document to stream to an HTTP client; the caller closes {@code content}.
 *
 * @param contentType detected MIME type
 * @param sizeBytes length
 * @param sha256 hex digest (public-content ETag)
 * @param content the bytes
 */
public record StreamedContent(
    String contentType, long sizeBytes, String sha256, InputStream content) {

  public StreamedContent {
    Objects.requireNonNull(contentType, "contentType");
    Objects.requireNonNull(sha256, "sha256");
    Objects.requireNonNull(content, "content");
  }
}
