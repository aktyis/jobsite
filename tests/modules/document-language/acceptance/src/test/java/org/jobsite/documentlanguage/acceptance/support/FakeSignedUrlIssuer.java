package org.jobsite.documentlanguage.acceptance.support;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.SignedUrl;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.port.SignedUrlIssuer;

/** {@link SignedUrlIssuer} with a fixed key: the URL names the document and its expiry only. */
public final class FakeSignedUrlIssuer implements SignedUrlIssuer {

  @Override
  public SignedUrl issue(StorageKey key, DocumentId id, Duration ttl, Instant now) {
    Instant expiresAt = now.plus(ttl);
    return new SignedUrl(
        URI.create(
            "https://jobsite.test/api/v1/document-contents/"
                + id.value()
                + "."
                + expiresAt.getEpochSecond()
                + ".fixed-key-signature"),
        expiresAt);
  }
}
