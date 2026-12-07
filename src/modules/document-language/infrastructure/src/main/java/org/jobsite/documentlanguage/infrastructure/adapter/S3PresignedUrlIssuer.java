package org.jobsite.documentlanguage.infrastructure.adapter;

import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.SignedUrl;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.port.SignedUrlIssuer;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

/**
 * S3 presigned GET URLs (package §5.1); the bytes bypass the application, so {@link #verify} keeps
 * the default (every token invalid).
 */
public class S3PresignedUrlIssuer implements SignedUrlIssuer {

  private final S3Presigner presigner;
  private final String bucket;

  public S3PresignedUrlIssuer(S3Presigner presigner, String bucket) {
    this.presigner = presigner;
    this.bucket = bucket;
  }

  @Override
  public SignedUrl issue(StorageKey key, DocumentId id, Duration ttl, Instant now) {
    PresignedGetObjectRequest presigned =
        presigner.presignGetObject(
            b -> b.signatureDuration(ttl).getObjectRequest(g -> g.bucket(bucket).key(key.value())));
    try {
      return new SignedUrl(presigned.url().toURI(), now.plus(ttl));
    } catch (URISyntaxException e) {
      throw new IllegalStateException("presigned URL is not a URI", e);
    }
  }
}
