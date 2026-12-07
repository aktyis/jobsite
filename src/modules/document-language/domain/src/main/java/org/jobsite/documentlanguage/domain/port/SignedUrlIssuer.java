package org.jobsite.documentlanguage.domain.port;

import java.time.Duration;
import java.time.Instant;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.SignedUrl;
import org.jobsite.documentlanguage.domain.model.StorageKey;

/** Issues short-lived links to one document's bytes (package §5.1). */
public interface SignedUrlIssuer {

  SignedUrl issue(StorageKey key, DocumentId id, Duration ttl, Instant now);

  /**
   * Verifies a token served by the application's own download endpoint ({@code
   * /api/v1/document-contents/{token}}, local HMAC adapter only). Issuers whose links bypass the
   * application (S3 presigned URLs) reject every token: {@code SIGNED_URL_INVALID}.
   *
   * @return the document the token is bound to, {@code SIGNED_URL_INVALID} or {@code
   *     SIGNED_URL_EXPIRED}
   */
  default Result<DocumentId> verify(String token, Instant now) {
    return Result.failure(DocumentLanguageErrors.signedUrlInvalid());
  }
}
