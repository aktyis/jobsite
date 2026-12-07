package org.jobsite.documentlanguage.domain.port;

import java.net.URI;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** Stable public URL of a public-purpose document (package §5.1, XR-18). */
public interface PublicUrlBuilder {

  URI build(DocumentId id);
}
