package org.jobsite.content.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/** BC-06 error catalogue (slice plan rule 5, Q-BC06-PL-01). */
public final class ContentErrors {

  public static final String INVALID_QUERY = "CONTENT_INVALID_QUERY";
  public static final String NOT_FOUND = "CONTENT_NOT_FOUND";
  public static final String HELP_ARTICLE_NOT_FOUND = "CONTENT_HELP_ARTICLE_NOT_FOUND";
  public static final String FEEDBACK_COMMENT_TOO_LONG = "CONTENT_FEEDBACK_COMMENT_TOO_LONG";
  public static final String FEEDBACK_COMMENT_LANGUAGE_REQUIRED =
      "CONTENT_FEEDBACK_COMMENT_LANGUAGE_REQUIRED";
  public static final String SOURCE_UNAVAILABLE = "CONTENT_SOURCE_UNAVAILABLE";
  public static final String WEBHOOK_UNAUTHORIZED = "CONTENT_WEBHOOK_UNAUTHORIZED";
  public static final String FORBIDDEN = "COMMON_FORBIDDEN";
  public static final String MFA_REQUIRED = "COMMON_MFA_REQUIRED";

  private ContentErrors() {}

  public static Error invalidQuery(String message) {
    return Error.validation(INVALID_QUERY, message);
  }

  public static Error notFound() {
    return Error.notFound(NOT_FOUND, "The content was not found.");
  }

  public static Error helpArticleNotFound() {
    return Error.notFound(HELP_ARTICLE_NOT_FOUND, "The help article was not found.");
  }

  public static Error commentTooLong() {
    return Error.validation(
        FEEDBACK_COMMENT_TOO_LONG, "The comment must not be longer than 500 characters.");
  }

  public static Error commentLanguageRequired() {
    return Error.validation(
        FEEDBACK_COMMENT_LANGUAGE_REQUIRED, "A comment needs its language (ar or en).");
  }

  public static Error sourceUnavailable() {
    return Error.unavailable(SOURCE_UNAVAILABLE, "The content source is unavailable.");
  }

  public static Error webhookUnauthorized() {
    return Error.unauthenticated(WEBHOOK_UNAUTHORIZED, "The webhook secret is invalid.");
  }

  public static Error forbidden() {
    return Error.forbidden(FORBIDDEN, "Access is denied.");
  }

  public static Error mfaRequired() {
    return Error.forbidden(MFA_REQUIRED, "Multi-factor authentication is required.");
  }
}
