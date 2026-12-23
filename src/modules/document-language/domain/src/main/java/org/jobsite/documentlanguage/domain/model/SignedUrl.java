package org.jobsite.documentlanguage.domain.model;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * Short-lived link to one private document's bytes (package §5.3).
 *
 * @param url the link
 * @param expiresAt when it stops working
 */
public record SignedUrl(URI url, Instant expiresAt) implements ValueObject {

  public SignedUrl {
    Objects.requireNonNull(url, "url");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }
}
