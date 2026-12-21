package org.jobsite.content.application.query;

/**
 * The CMS is down and no usable cached value exists (package §7). Handlers turn it into {@code
 * CONTENT_SOURCE_UNAVAILABLE}; it never leaves the application layer.
 */
public final class ContentSourceUnavailableException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ContentSourceUnavailableException(Throwable cause) {
    super("content source unavailable", cause);
  }
}
