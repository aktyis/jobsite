package org.jobsite.jobdiscovery.application.testkit;

import java.net.URI;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.jobdiscovery.domain.port.LogoUrlPort;

/** BC-03 logo fake: {@code https://cdn.test/<documentId>} or, when failing, nothing. */
public final class FakeLogoUrlPort implements LogoUrlPort {

  private boolean failing;
  private boolean throwing;

  /** While true {@code publicUrl} answers empty (the adapter's mapping of a {@code Failure}). */
  public void failing(boolean value) {
    failing = value;
  }

  /** While true {@code publicUrl} throws. */
  public void throwing(boolean value) {
    throwing = value;
  }

  public static URI urlOf(DocumentId id) {
    return URI.create("https://cdn.test/" + id.value());
  }

  @Override
  public Optional<URI> publicUrl(DocumentId id) {
    if (throwing) {
      throw new IllegalStateException("BC-03 is down (test)");
    }
    return failing ? Optional.empty() : Optional.of(urlOf(id));
  }
}
