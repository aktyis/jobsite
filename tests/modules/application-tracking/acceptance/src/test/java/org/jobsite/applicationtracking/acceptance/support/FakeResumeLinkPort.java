package org.jobsite.applicationtracking.acceptance.support;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.port.ResumeLinkPort;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/**
 * Port fake for BC-03 {@code DocumentStore.signedUrl}: a registered document answers a URL, any
 * other (deleted CV, storage outage) answers empty. It records every call, because the real {@code
 * DocumentStore.signedUrl} signs any document without an ownership check (slice plan G2), so the
 * port must be called only after every access check has passed.
 */
public final class FakeResumeLinkPort implements ResumeLinkPort {

  /** One recorded call. */
  public record Call(DocumentId document, Duration ttl) {}

  private final Map<DocumentId, URI> urls = new HashMap<>();
  private final List<Call> calls = new ArrayList<>();

  public void put(DocumentId document, URI url) {
    urls.put(document, url);
  }

  public void remove(DocumentId document) {
    urls.remove(document);
  }

  public List<Call> calls() {
    return List.copyOf(calls);
  }

  public void clearCalls() {
    calls.clear();
  }

  @Override
  public Optional<URI> signedUrl(DocumentId id, Duration ttl) {
    calls.add(new Call(id, ttl));
    return Optional.ofNullable(urls.get(id));
  }
}
