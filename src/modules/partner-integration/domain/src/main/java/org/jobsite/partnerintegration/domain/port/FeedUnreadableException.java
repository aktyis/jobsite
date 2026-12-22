package org.jobsite.partnerintegration.domain.port;

/** The partner file cannot be read (not UTF-8, empty, bad or duplicate header, bad CSV). */
public class FeedUnreadableException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public FeedUnreadableException(String message) {
    super(message, null, false, false);
  }
}
