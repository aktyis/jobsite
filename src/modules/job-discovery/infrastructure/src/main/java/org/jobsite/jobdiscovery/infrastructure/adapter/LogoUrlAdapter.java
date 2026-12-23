package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.jobdiscovery.domain.port.LogoUrlPort;
import org.springframework.beans.factory.ObjectProvider;

/** BC-03 {@link DocumentStore}: the public URL of a company logo. */
public final class LogoUrlAdapter implements LogoUrlPort {

  private final ObjectProvider<DocumentStore> upstream;

  public LogoUrlAdapter(ObjectProvider<DocumentStore> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Optional<URI> publicUrl(DocumentId id) {
    Result<URI> r = upstream.getObject().publicUrl(id);
    return r.isSuccess() ? Optional.ofNullable(r.value()) : Optional.empty();
  }
}
