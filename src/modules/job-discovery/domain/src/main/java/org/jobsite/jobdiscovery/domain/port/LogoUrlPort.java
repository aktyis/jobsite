package org.jobsite.jobdiscovery.domain.port;

import java.net.URI;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** BC-03 public URL of a company logo; empty when there is none. */
public interface LogoUrlPort {

  Optional<URI> publicUrl(DocumentId id);
}
