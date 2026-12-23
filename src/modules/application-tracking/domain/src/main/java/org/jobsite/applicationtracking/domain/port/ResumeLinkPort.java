package org.jobsite.applicationtracking.domain.port;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/**
 * BC-03: a signed link to the CV. The provider signs any document without an ownership check, so
 * callers use it only after every access check passed. Empty when the document is gone or the store
 * is down.
 */
public interface ResumeLinkPort {

  Optional<URI> signedUrl(DocumentId id, Duration ttl);
}
