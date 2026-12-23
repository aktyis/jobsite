package org.jobsite.partnerintegration.domain.model;

/** The partner's own identifier of a job, from the field mapped to IDENTIFIER. */
public record ExternalJobRef(String value) {

  public static final int MAX_LENGTH = 255;

  public ExternalJobRef {
    if (value == null || value.isBlank() || value.length() > MAX_LENGTH) {
      throw new IllegalArgumentException("invalid external job ref");
    }
  }
}
