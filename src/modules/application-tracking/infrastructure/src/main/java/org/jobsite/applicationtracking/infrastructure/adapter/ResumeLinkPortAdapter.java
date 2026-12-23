package org.jobsite.applicationtracking.infrastructure.adapter;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.port.ResumeLinkPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-03 {@code DocumentStore.signedUrl} as the {@link ResumeLinkPort}. The provider signs any
 * document without an ownership check (a command, no actor), so the caller has already checked
 * access. A deleted CV ({@code DOCUMENT_LANGUAGE_NOT_FOUND}), a storage outage and any failure give
 * an empty answer; the log carries the code only, never the URL (it is a credential).
 */
public final class ResumeLinkPortAdapter implements ResumeLinkPort {

  private static final System.Logger LOG = System.getLogger(ResumeLinkPortAdapter.class.getName());

  static final String NOT_FOUND = "DOCUMENT_LANGUAGE_NOT_FOUND";

  private final ObjectProvider<DocumentStore> upstream;

  public ResumeLinkPortAdapter(ObjectProvider<DocumentStore> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Optional<URI> signedUrl(DocumentId id, Duration ttl) {
    Result<SignedUrlView> result;
    try {
      result = upstream.getObject().signedUrl(id, ttl);
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "resume link failed: documentId="
              + id.value()
              + " error="
              + e.getClass().getSimpleName());
      return Optional.empty();
    }
    if (result.isSuccess()) {
      return Optional.ofNullable(result.value().url());
    }
    if (!NOT_FOUND.equals(result.error().code())) {
      LOG.log(
          System.Logger.Level.WARNING,
          "resume link not issued: documentId=" + id.value() + " code=" + result.error().code());
    }
    return Optional.empty();
  }
}
