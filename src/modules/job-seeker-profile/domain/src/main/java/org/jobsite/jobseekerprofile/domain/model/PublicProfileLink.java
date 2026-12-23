package org.jobsite.jobseekerprofile.domain.model;

import java.time.Instant;
import java.util.Objects;

/** The public profile link token (INV-BC04-05). */
public record PublicProfileLink(String token, Instant createdAt) {

  public PublicProfileLink {
    Objects.requireNonNull(token, "token");
    Objects.requireNonNull(createdAt, "createdAt");
  }
}
